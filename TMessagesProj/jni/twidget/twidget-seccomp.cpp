// The widget engine process's own seccomp-bpf filter (WidgetEngineService#onCreate), on top of SELinux isolated_app and
// the zygote's app filter: code that escapes the JavaScript engine or the renderer should find no way to start programs or processes, and as little
// of the kernel's attack surface (device drivers, perf events, eBPF, userfaultfd, io_uring, keyrings, ptrace) as
// possible.
//
// Three kinds of rule. The calls nothing in an app process makes and exploits do (KILL) end the process, which the
// client restarts. Process creation and exec are refused (EPERM). The calls the engine has no use for but a system
// library on some device might make (DENY: splice, kernel AIO, System V IPC, message queues, serving a socket,
// MSG_OOB, ...) are refused with EPERM, so that a harmless caller fails softly.
//
// ioctl is the widest door a process has into the kernel: every driver whose node the device's policy lets an app
// open (on a Qualcomm phone the FastRPC one, /dev/adsprpc-smd) takes its commands there. The engine needs a handful:
// binder's, ashmem's, the terminal and file ones libc and Java make, and ART's on its userfaultfd. Those are let
// through by their exact numbers (userfaultfd's by their type, new ones come with ART's updates); every other
// command gets ENOTTY, what a file that does not know the command answers, before any driver sees it.
//
// Two modes. Enforce is the above. Audit: the same calls trap (SIGSYS); the handler records them, logged by a thread
// as "TwidgetSeccomp" lines (an ioctl with its command), and makes the call itself through an escape hatch the filter
// lets through (instruction_pointer at twidget_sc_gadget_ip), so nothing changes but the log: the way to see what a
// device's engine calls before a rule is added. Process creation and exec are refused (EPERM) even then: they cannot
// be redone from a signal handler, and the engine never needs them. A trapped call from a thread that has SIGSYS
// blocked (a signal handler's: ART's GC makes userfaultfd ioctls from one) kills the process, the kernel resets the
// handler; the allowed ioctls never trap, in either mode.
//
// Needs SECCOMP_FILTER_FLAG_TSYNC (Linux 3.17; every device from Android 8): ART's threads exist before the service
// starts. A kernel without seccomp or TSYNC (ENOSYS, EINVAL: some Android 6/7 devices) gets no filter, and the service
// then makes no session (WidgetEngineService): no widgets there rather than widgets with the kernel open.
//
// SECCOMP_RET_KILL_PROCESS is Linux 4.14. An older kernel reads it as "kill the thread", which would leave the engine
// alive and stuck, so there the dangerous calls trap instead (SIGSYS, with no handler of ours: its default ends the
// process; code that took the handler over only gets its call refused).
//
// What the filter cannot narrow: 32-bit x86 reaches sockets through socketcall, whose arguments are in memory (bionic
// has no other path there, so it stays allowed; the direct calls are filtered), openat (its path is in memory: which
// nodes open is the device policy's; what can be done with one is the ioctl rule's), and the calls ART itself needs
// with arguments an exploit wants too (mmap and mprotect with PROT_EXEC for the JIT, memfd_create, futex, prctl).

#include <jni.h>
#include <android/log.h>
#include <asm/unistd.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/android/binder.h>
#include <linux/ashmem.h>
#include <linux/audit.h>
#include <linux/filter.h>
#include <linux/incrementalfs.h>
#include <linux/seccomp.h>
#include <linux/userfaultfd.h>
#include <pthread.h>
#include <sched.h>
#include <signal.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/prctl.h>
#include <sys/socket.h>
#include <sys/syscall.h>
#include <ucontext.h>
#include <unistd.h>

#include <atomic>
#include <vector>

#define TAG "TwidgetSeccomp"

#ifndef SECCOMP_RET_KILL_PROCESS
#define SECCOMP_RET_KILL_PROCESS 0x80000000U
#endif
#ifndef SECCOMP_FILTER_FLAG_TSYNC
#define SECCOMP_FILTER_FLAG_TSYNC 1
#endif
#ifndef SECCOMP_SET_MODE_FILTER
#define SECCOMP_SET_MODE_FILTER 1
#endif
#ifndef SYS_SECCOMP
#define SYS_SECCOMP 1
#endif
#ifndef CLONE_NEWTIME
#define CLONE_NEWTIME 0x00000080
#endif
#ifndef CLONE_NEWCGROUP
#define CLONE_NEWCGROUP 0x02000000
#endif
// Every namespace a clone could create: refused even with CLONE_THREAD (the kernel refuses most combinations itself).
constexpr uint32_t CLONE_NEW_ANY = CLONE_NEWTIME | CLONE_NEWNS | CLONE_NEWCGROUP | CLONE_NEWUTS | CLONE_NEWIPC |
        CLONE_NEWUSER | CLONE_NEWPID | CLONE_NEWNET;

extern "C" long twidget_sc_gadget(long nr, long a0, long a1, long a2, long a3, long a4, long a5);
extern "C" char twidget_sc_gadget_ip[];

// The escape hatch: one syscall instruction, at a known address right before twidget_sc_gadget_ip (where the kernel
// reports the instruction pointer of a syscall, after its instruction).
#if defined(__aarch64__)
#define TW_ARCH AUDIT_ARCH_AARCH64
asm(R"(
    .text
    .p2align 2
    .globl twidget_sc_gadget
    .hidden twidget_sc_gadget
    .type twidget_sc_gadget, %function
twidget_sc_gadget:
    mov x8, x0
    mov x0, x1
    mov x1, x2
    mov x2, x3
    mov x3, x4
    mov x4, x5
    mov x5, x6
    svc #0
    .globl twidget_sc_gadget_ip
    .hidden twidget_sc_gadget_ip
twidget_sc_gadget_ip:
    ret
    .size twidget_sc_gadget, . - twidget_sc_gadget
)");
#elif defined(__arm__)
#define TW_ARCH AUDIT_ARCH_ARM
asm(R"(
    .text
    .p2align 2
    .arm
    .globl twidget_sc_gadget
    .hidden twidget_sc_gadget
    .type twidget_sc_gadget, %function
twidget_sc_gadget:
    push {r4, r5, r7, lr}
    mov r7, r0
    mov r0, r1
    mov r1, r2
    mov r2, r3
    ldr r3, [sp, #16]
    ldr r4, [sp, #20]
    ldr r5, [sp, #24]
    svc #0
    .globl twidget_sc_gadget_ip
    .hidden twidget_sc_gadget_ip
twidget_sc_gadget_ip:
    pop {r4, r5, r7, pc}
    .size twidget_sc_gadget, . - twidget_sc_gadget
)");
#elif defined(__x86_64__)
#define TW_ARCH AUDIT_ARCH_X86_64
asm(R"(
    .text
    .globl twidget_sc_gadget
    .hidden twidget_sc_gadget
    .type twidget_sc_gadget, @function
twidget_sc_gadget:
    mov %rdi, %rax
    mov %rsi, %rdi
    mov %rdx, %rsi
    mov %rcx, %rdx
    mov %r8, %r10
    mov %r9, %r8
    mov 8(%rsp), %r9
    syscall
    .globl twidget_sc_gadget_ip
    .hidden twidget_sc_gadget_ip
twidget_sc_gadget_ip:
    ret
    .size twidget_sc_gadget, . - twidget_sc_gadget
)");
#elif defined(__i386__)
#define TW_ARCH AUDIT_ARCH_I386
asm(R"(
    .text
    .globl twidget_sc_gadget
    .hidden twidget_sc_gadget
    .type twidget_sc_gadget, @function
twidget_sc_gadget:
    push %ebp
    push %edi
    push %esi
    push %ebx
    mov 20(%esp), %eax
    mov 24(%esp), %ebx
    mov 28(%esp), %ecx
    mov 32(%esp), %edx
    mov 36(%esp), %esi
    mov 40(%esp), %edi
    mov 44(%esp), %ebp
    int $0x80
    .globl twidget_sc_gadget_ip
    .hidden twidget_sc_gadget_ip
twidget_sc_gadget_ip:
    pop %ebx
    pop %esi
    pop %edi
    pop %ebp
    ret
    .size twidget_sc_gadget, . - twidget_sc_gadget
)");
#else
#error "twidget seccomp: unknown architecture"
#endif

namespace {

enum Kind {
    KILL,     // never needed; enforce kills the process
    NO_PROC,  // process creation, exec: EPERM in both modes
    DENY,     // nothing the engine does; enforce answers EPERM
};

struct Rule {
    int nr;
    const char *name;
    Kind kind;
};

#define R(name, kind) {__NR_##name, #name, kind}
const Rule RULES[] = {
    R(execve, NO_PROC),
#ifdef __NR_execveat
    R(execveat, NO_PROC),
#endif
#ifdef __NR_fork
    R(fork, NO_PROC),
#endif
#ifdef __NR_vfork
    R(vfork, NO_PROC),
#endif
    R(ptrace, KILL),
    R(process_vm_readv, KILL),
    R(process_vm_writev, KILL),
    R(perf_event_open, KILL),
#ifdef __NR_bpf
    R(bpf, KILL),
#endif
#ifdef __NR_io_uring_setup
    R(io_uring_setup, KILL),
    R(io_uring_enter, KILL),
    R(io_uring_register, KILL),
#endif
    R(add_key, KILL),
    R(request_key, KILL),
    R(keyctl, KILL),
    R(kexec_load, KILL),
#ifdef __NR_kexec_file_load
    R(kexec_file_load, KILL),
#endif
    R(init_module, KILL),
    R(finit_module, KILL),
    R(delete_module, KILL),
    R(unshare, KILL),
    R(setns, KILL),
    R(mount, KILL),
    R(umount2, KILL),
    R(pivot_root, KILL),
    R(chroot, KILL),
    R(swapon, KILL),
    R(swapoff, KILL),
    R(reboot, KILL),
    R(acct, KILL),
    R(name_to_handle_at, KILL),
    R(open_by_handle_at, KILL),
#ifdef __NR_iopl
    R(iopl, KILL),
#endif
#ifdef __NR_ioperm
    R(ioperm, KILL),
#endif
#ifdef __NR_modify_ldt
    R(modify_ldt, KILL),
#endif
    // The engine uses none of these: other ways to move pages between files and pipes, System V IPC and POSIX
    // message queues, kernel AIO, other processes by pidfd, NUMA placement, the new mount calls, the clock and the
    // host's name, device nodes, and serving a socket (the engine's sockets are logd's, which it connects to).
#ifdef __NR_splice
    R(splice, DENY),
#endif
#ifdef __NR_tee
    R(tee, DENY),
#endif
#ifdef __NR_vmsplice
    R(vmsplice, DENY),
#endif
#ifdef __NR_shmget
    R(shmget, DENY),
#endif
#ifdef __NR_shmat
    R(shmat, DENY),
#endif
#ifdef __NR_shmdt
    R(shmdt, DENY),
#endif
#ifdef __NR_shmctl
    R(shmctl, DENY),
#endif
#ifdef __NR_semget
    R(semget, DENY),
#endif
#ifdef __NR_semop
    R(semop, DENY),
#endif
#ifdef __NR_semctl
    R(semctl, DENY),
#endif
#ifdef __NR_semtimedop
    R(semtimedop, DENY),
#endif
#ifdef __NR_semtimedop_time64
    R(semtimedop_time64, DENY),
#endif
#ifdef __NR_msgget
    R(msgget, DENY),
#endif
#ifdef __NR_msgsnd
    R(msgsnd, DENY),
#endif
#ifdef __NR_msgrcv
    R(msgrcv, DENY),
#endif
#ifdef __NR_msgctl
    R(msgctl, DENY),
#endif
#ifdef __NR_ipc
    R(ipc, DENY),
#endif
#ifdef __NR_mq_open
    R(mq_open, DENY),
#endif
#ifdef __NR_mq_unlink
    R(mq_unlink, DENY),
#endif
#ifdef __NR_mq_timedsend
    R(mq_timedsend, DENY),
#endif
#ifdef __NR_mq_timedsend_time64
    R(mq_timedsend_time64, DENY),
#endif
#ifdef __NR_mq_timedreceive
    R(mq_timedreceive, DENY),
#endif
#ifdef __NR_mq_timedreceive_time64
    R(mq_timedreceive_time64, DENY),
#endif
#ifdef __NR_mq_notify
    R(mq_notify, DENY),
#endif
#ifdef __NR_mq_getsetattr
    R(mq_getsetattr, DENY),
#endif
#ifdef __NR_io_setup
    R(io_setup, DENY),
#endif
#ifdef __NR_io_destroy
    R(io_destroy, DENY),
#endif
#ifdef __NR_io_submit
    R(io_submit, DENY),
#endif
#ifdef __NR_io_cancel
    R(io_cancel, DENY),
#endif
#ifdef __NR_io_getevents
    R(io_getevents, DENY),
#endif
#ifdef __NR_io_pgetevents
    R(io_pgetevents, DENY),
#endif
#ifdef __NR_io_pgetevents_time64
    R(io_pgetevents_time64, DENY),
#endif
#ifdef __NR_fanotify_init
    R(fanotify_init, DENY),
#endif
#ifdef __NR_fanotify_mark
    R(fanotify_mark, DENY),
#endif
#ifdef __NR_pidfd_open
    R(pidfd_open, DENY),
#endif
#ifdef __NR_pidfd_getfd
    R(pidfd_getfd, DENY),
#endif
#ifdef __NR_pidfd_send_signal
    R(pidfd_send_signal, DENY),
#endif
#ifdef __NR_process_madvise
    R(process_madvise, DENY),
#endif
#ifdef __NR_process_mrelease
    R(process_mrelease, DENY),
#endif
#ifdef __NR_kcmp
    R(kcmp, DENY),
#endif
#ifdef __NR_move_pages
    R(move_pages, DENY),
#endif
#ifdef __NR_migrate_pages
    R(migrate_pages, DENY),
#endif
#ifdef __NR_mbind
    R(mbind, DENY),
#endif
#ifdef __NR_set_mempolicy
    R(set_mempolicy, DENY),
#endif
#ifdef __NR_set_mempolicy_home_node
    R(set_mempolicy_home_node, DENY),
#endif
#ifdef __NR_remap_file_pages
    R(remap_file_pages, DENY),
#endif
#ifdef __NR_memfd_secret
    R(memfd_secret, DENY),
#endif
#ifdef __NR_open_tree
    R(open_tree, DENY),
#endif
#ifdef __NR_move_mount
    R(move_mount, DENY),
#endif
#ifdef __NR_fsopen
    R(fsopen, DENY),
#endif
#ifdef __NR_fsconfig
    R(fsconfig, DENY),
#endif
#ifdef __NR_fsmount
    R(fsmount, DENY),
#endif
#ifdef __NR_fspick
    R(fspick, DENY),
#endif
#ifdef __NR_mount_setattr
    R(mount_setattr, DENY),
#endif
#ifdef __NR_quotactl
    R(quotactl, DENY),
#endif
#ifdef __NR_quotactl_fd
    R(quotactl_fd, DENY),
#endif
#ifdef __NR_syslog
    R(syslog, DENY),
#endif
#ifdef __NR_settimeofday
    R(settimeofday, DENY),
#endif
#ifdef __NR_clock_settime
    R(clock_settime, DENY),
#endif
#ifdef __NR_clock_settime64
    R(clock_settime64, DENY),
#endif
#ifdef __NR_clock_adjtime
    R(clock_adjtime, DENY),
#endif
#ifdef __NR_clock_adjtime64
    R(clock_adjtime64, DENY),
#endif
#ifdef __NR_adjtimex
    R(adjtimex, DENY),
#endif
#ifdef __NR_sethostname
    R(sethostname, DENY),
#endif
#ifdef __NR_setdomainname
    R(setdomainname, DENY),
#endif
#ifdef __NR_vhangup
    R(vhangup, DENY),
#endif
#ifdef __NR_nfsservctl
    R(nfsservctl, DENY),
#endif
#ifdef __NR_lookup_dcookie
    R(lookup_dcookie, DENY),
#endif
#ifdef __NR_mknod
    R(mknod, DENY),
#endif
#ifdef __NR_mknodat
    R(mknodat, DENY),
#endif
#ifdef __NR_uselib
    R(uselib, DENY),
#endif
#ifdef __NR_vm86
    R(vm86, DENY),
#endif
#ifdef __NR_vm86old
    R(vm86old, DENY),
#endif
#ifdef __NR_bind
    R(bind, DENY),
#endif
#ifdef __NR_listen
    R(listen, DENY),
#endif
#ifdef __NR_accept
    R(accept, DENY),
#endif
#ifdef __NR_accept4
    R(accept4, DENY),
#endif
};
#undef R

// The ioctl commands let through, by their numbers (the low word of the argument, as the kernel reads it).
const uint32_t IOCTLS[] = {
    // Binder: every call to and from the client. WRITE_READ in both sizes a 32-bit process may use (the binder
    // protocol with 32-bit sizes on old kernels, 64-bit since).
    static_cast<uint32_t>(_IOWR('b', 1, char[48])),
#if !defined(__LP64__)
    static_cast<uint32_t>(_IOWR('b', 1, char[24])),
#endif
    static_cast<uint32_t>(BINDER_SET_IDLE_TIMEOUT),
    static_cast<uint32_t>(BINDER_SET_MAX_THREADS),
    static_cast<uint32_t>(BINDER_SET_IDLE_PRIORITY),
    static_cast<uint32_t>(BINDER_THREAD_EXIT),
    static_cast<uint32_t>(BINDER_VERSION),
    static_cast<uint32_t>(_IOW('b', 16, __u32)),      // BINDER_ENABLE_ONEWAY_SPAM_DETECTION
    static_cast<uint32_t>(_IOWR('b', 17, char[12])),  // BINDER_GET_EXTENDED_ERROR
    // Ashmem: ART's named mappings before Android 10, shared memory since.
    static_cast<uint32_t>(ASHMEM_SET_NAME),
    static_cast<uint32_t>(ASHMEM_GET_NAME),
    static_cast<uint32_t>(ASHMEM_SET_SIZE),
    static_cast<uint32_t>(ASHMEM_GET_SIZE),
    static_cast<uint32_t>(ASHMEM_SET_PROT_MASK),
    static_cast<uint32_t>(ASHMEM_GET_PROT_MASK),
    static_cast<uint32_t>(ASHMEM_PIN),
    static_cast<uint32_t>(ASHMEM_UNPIN),
    static_cast<uint32_t>(ASHMEM_GET_PIN_STATUS),
    static_cast<uint32_t>(_IOR(__ASHMEMIOC, 11, unsigned long)),  // ASHMEM_GET_FILE_ID
    // What libc and Java ask of any descriptor: is it a terminal, how much is there to read or still to send,
    // non-blocking and close-on-exec.
    TCGETS,
    TIOCOUTQ,
    FIONREAD,
    FIONBIO,
    FIONCLEX,
    FIOCLEX,
    // An APK on the incremental file system (installed while it downloads): is the file all there.
    static_cast<uint32_t>(INCFS_IOC_GET_FILLED_BLOCKS),
    static_cast<uint32_t>(INCFS_IOC_GET_BLOCK_COUNT),
};

// The ioctl rule's jumps are one byte: the block is two instructions a command and four more.
static_assert(sizeof(IOCTLS) / sizeof(IOCTLS[0]) <= 120, "too many ioctl commands for one block");

// Calls that take MSG_* flags, and in which argument: MSG_OOB (out-of-band data, on AF_UNIX since Linux 5.15, a bug
// source since) is refused.
struct Flagged {
    int nr;
    const char *name;
    int flags;
};
const Flagged OOB_CALLS[] = {
#ifdef __NR_sendto
    {__NR_sendto, "sendto", 3},
#endif
#ifdef __NR_sendmsg
    {__NR_sendmsg, "sendmsg", 2},
#endif
#ifdef __NR_sendmmsg
    {__NR_sendmmsg, "sendmmsg", 3},
#endif
#ifdef __NR_recvfrom
    {__NR_recvfrom, "recvfrom", 3},
#endif
#ifdef __NR_recvmsg
    {__NR_recvmsg, "recvmsg", 2},
#endif
#ifdef __NR_recvmmsg
    {__NR_recvmmsg, "recvmmsg", 3},
#endif
#ifdef __NR_recvmmsg_time64
    {__NR_recvmmsg_time64, "recvmmsg", 3},
#endif
#ifdef __NR_send
    {__NR_send, "send", 3},
#endif
#ifdef __NR_recv
    {__NR_recv, "recv", 3},
#endif
};

// Calls with no rule that a running engine makes all the time: answered first, before the rules are gone through.
const int HOT_CALLS[] = {
    __NR_futex,
#ifdef __NR_futex_time64
    __NR_futex_time64,
#endif
    __NR_read,
    __NR_write,
    __NR_writev,
    __NR_epoll_pwait,
    __NR_madvise,
    __NR_mprotect,
    __NR_munmap,
#ifdef __NR_mmap
    __NR_mmap,
#endif
#ifdef __NR_mmap2
    __NR_mmap2,
#endif
    __NR_rt_sigprocmask,
    __NR_clock_gettime,
#ifdef __NR_clock_gettime64
    __NR_clock_gettime64,
#endif
    __NR_gettid,
    __NR_getpid,
    __NR_close,
};

bool enforcing;
// Our traps carry this in SECCOMP_RET_DATA (si_errno): SIGSYS also comes from the zygote's own app filter, whose calls
// go to the handler that was there before (debuggerd's), as without ours.
constexpr uint32_t TRAP_DATA = 0x5eed;
struct sigaction previous;

// What the handler saw, async-signal-safe: counts by syscall number.
constexpr int MAX_NR = 1024;
std::atomic<uint32_t> counts[MAX_NR];

// The ioctl commands the handler saw that are not let through: the first MAX_IOCTLS different ones, with counts.
constexpr int MAX_IOCTLS = 64;
std::atomic<uint32_t> ioctlSeen[MAX_IOCTLS], ioctlCounts[MAX_IOCTLS];

void noteIoctl(uint32_t command) {
    if (command == 0) command = ~0u;  // 0 marks a free slot
    for (int i = 0; i < MAX_IOCTLS; i++) {
        uint32_t seen = ioctlSeen[i].load(std::memory_order_relaxed);
        if (seen == 0 && ioctlSeen[i].compare_exchange_strong(seen, command, std::memory_order_relaxed)) seen = command;
        if (seen == command) {
            ioctlCounts[i].fetch_add(1, std::memory_order_relaxed);
            return;
        }
    }
}

const char *nameOf(int nr) {
    for (const Rule &rule : RULES)
        if (rule.nr == nr) return rule.name;
#ifdef __NR_socket
    if (nr == __NR_socket) return "socket";
#endif
#ifdef __NR_socketpair
    if (nr == __NR_socketpair) return "socketpair";
#endif
    if (nr == __NR_clone) return "clone";
    if (nr == __NR_ioctl) return "ioctl";
    for (const Flagged &call : OOB_CALLS)
        if (call.nr == nr) return call.name;
#ifdef __NR_userfaultfd
    if (nr == __NR_userfaultfd) return "userfaultfd";
#endif
    return "?";
}

bool noProcess(int nr) {
    for (const Rule &rule : RULES)
        if (rule.nr == nr) return rule.kind == NO_PROC;
    return nr == __NR_clone;  // only a clone without CLONE_THREAD traps
}

void setResult(void *context, long result) {
    auto *uc = static_cast<ucontext_t *>(context);
#if defined(__aarch64__)
    uc->uc_mcontext.regs[0] = result;
#elif defined(__arm__)
    uc->uc_mcontext.arm_r0 = result;
#elif defined(__x86_64__)
    uc->uc_mcontext.gregs[REG_RAX] = result;
#elif defined(__i386__)
    uc->uc_mcontext.gregs[REG_EAX] = result;
#endif
}

std::atomic<uint32_t> systemBlocked[MAX_NR];
// SIGSYS that is not ours (the zygote's app filter), counted for the reporter: logging is not async-signal-safe.
std::atomic<uint32_t> foreignTraps;

void onSigsys(int signal, siginfo_t *info, void *context) {
    // Our own call, redone in the audit handler (SA_NODEFER brings it here): the system's filter refuses it too, and
    // stacked filters report the newest one's data, ours. Without our filter the original call would have hit the
    // system's trap; the engine gets ENOSYS instead, and the log says so.
    if (info->si_call_addr == static_cast<void *>(twidget_sc_gadget_ip)) {
        int nr = info->si_syscall;
        if (nr >= 0 && nr < MAX_NR) systemBlocked[nr].fetch_add(1, std::memory_order_relaxed);
        setResult(context, -ENOSYS);
        return;
    }
    if (info->si_errno != static_cast<int>(TRAP_DATA)) {
        foreignTraps.fetch_add(1, std::memory_order_relaxed);
        if ((previous.sa_flags & SA_SIGINFO) && previous.sa_sigaction) {
            previous.sa_sigaction(signal, info, context);
        } else if (previous.sa_handler != SIG_IGN && previous.sa_handler != SIG_DFL && previous.sa_handler) {
            previous.sa_handler(signal);
        } else {
            sigaction(SIGSYS, &previous, nullptr);
            raise(SIGSYS);
        }
        return;
    }
    int saved = errno;
    auto *uc = static_cast<ucontext_t *>(context);
    long nr = info->si_syscall, a[6];
#if defined(__aarch64__)
    for (int i = 0; i < 6; i++) a[i] = uc->uc_mcontext.regs[i];
#elif defined(__arm__)
    a[0] = uc->uc_mcontext.arm_r0; a[1] = uc->uc_mcontext.arm_r1; a[2] = uc->uc_mcontext.arm_r2;
    a[3] = uc->uc_mcontext.arm_r3; a[4] = uc->uc_mcontext.arm_r4; a[5] = uc->uc_mcontext.arm_r5;
#elif defined(__x86_64__)
    const greg_t *g = uc->uc_mcontext.gregs;
    a[0] = g[REG_RDI]; a[1] = g[REG_RSI]; a[2] = g[REG_RDX]; a[3] = g[REG_R10]; a[4] = g[REG_R8]; a[5] = g[REG_R9];
#elif defined(__i386__)
    const greg_t *g = uc->uc_mcontext.gregs;
    a[0] = g[REG_EBX]; a[1] = g[REG_ECX]; a[2] = g[REG_EDX]; a[3] = g[REG_ESI]; a[4] = g[REG_EDI]; a[5] = g[REG_EBP];
#endif
    if (nr >= 0 && nr < MAX_NR) counts[nr].fetch_add(1, std::memory_order_relaxed);
    if (nr == __NR_ioctl) noteIoctl(static_cast<uint32_t>(a[1]));
    long result = noProcess(static_cast<int>(nr)) ? -EPERM : twidget_sc_gadget(nr, a[0], a[1], a[2], a[3], a[4], a[5]);
    setResult(context, result);
    errno = saved;
}

// Logs what the handler recorded since the last pass, every two seconds.
void *reporter(void *) {
    static uint32_t logged[MAX_NR], loggedBlocked[MAX_NR], loggedForeign, loggedIoctls[MAX_IOCTLS];
    for (;;) {
        sleep(2);
        uint32_t foreign = foreignTraps.load(std::memory_order_relaxed);
        if (foreign != loggedForeign) {
            __android_log_print(ANDROID_LOG_ERROR, TAG, "foreign SIGSYS (the system filter's), x%u", foreign);
            loggedForeign = foreign;
        }
        for (int nr = 0; nr < MAX_NR; nr++) {
            uint32_t count = counts[nr].load(std::memory_order_relaxed);
            if (count != logged[nr]) {
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: %s (%d) x%u", nameOf(nr), nr, count);
                logged[nr] = count;
            }
            uint32_t blocked = systemBlocked[nr].load(std::memory_order_relaxed);
            if (blocked != loggedBlocked[nr]) {
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: %s (%d) refused by the system filter too, x%u",
                        nameOf(nr), nr, blocked);
                loggedBlocked[nr] = blocked;
            }
        }
        for (int i = 0; i < MAX_IOCTLS; i++) {
            uint32_t count = ioctlCounts[i].load(std::memory_order_relaxed);
            if (count != loggedIoctls[i]) {
                uint32_t command = ioctlSeen[i].load(std::memory_order_relaxed);
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: ioctl 0x%08x (type 0x%02x, nr %u) x%u", command,
                        (command >> 8) & 0xff, command & 0xff, count);
                loggedIoctls[i] = count;
            }
        }
    }
    return nullptr;
}

// The filter as BPF, built at run time for the gadget's address.
struct Program {
    std::vector<sock_filter> code;
    void op(uint16_t code_, uint32_t k, uint8_t jt = 0, uint8_t jf = 0) { code.push_back({code_, jt, jf, k}); }
    void load(uint32_t offset) { op(BPF_LD | BPF_W | BPF_ABS, offset); }
    void ret(uint32_t value) { op(BPF_RET | BPF_K, value); }
    // if (A == value) return result
    void ifEqual(uint32_t value, uint32_t result) {
        op(BPF_JMP | BPF_JEQ | BPF_K, value, 0, 1);
        ret(result);
    }
};

constexpr uint32_t argLow(int i) {
    return offsetof(seccomp_data, args) + 8 * i;  // little-endian: the low word first
}

constexpr uint32_t argHigh(int i) {
    return argLow(i) + 4;
}

// SECCOMP_RET_KILL_PROCESS, where the kernel has it (SECCOMP_GET_ACTION_AVAIL, Linux 4.14, itself unknown before).
bool killProcessAvailable() {
    uint32_t action = SECCOMP_RET_KILL_PROCESS;
    return syscall(__NR_seccomp, 2 /* SECCOMP_GET_ACTION_AVAIL */, 0, &action) == 0;
}

Program build(bool enforce) {
    const uint32_t trap = SECCOMP_RET_TRAP | TRAP_DATA;
    const uint32_t killProcess = killProcessAvailable() ? SECCOMP_RET_KILL_PROCESS : static_cast<uint32_t>(SECCOMP_RET_TRAP);
    const uint32_t kill = enforce ? killProcess : trap;
    const uint32_t noProc = enforce ? (SECCOMP_RET_ERRNO | EPERM) : trap;
    const uint32_t denied = enforce ? (SECCOMP_RET_ERRNO | EPERM) : trap;
    const uint32_t noIoctl = enforce ? (SECCOMP_RET_ERRNO | ENOTTY) : trap;
    Program p;

    // Another architecture's calls (int 0x80 from x86_64) would get around every number below.
    p.load(offsetof(seccomp_data, arch));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, TW_ARCH, 1, 0);
    p.ret(enforce ? killProcess : (SECCOMP_RET_ERRNO | ENOSYS));

#if defined(__x86_64__)
    // The x32 ABI: the same arch, the numbers with bit 30 set, which the kernel masks off after the filter. Every rule
    // below compares the 64-bit numbers, so x32 calls (on kernels built with it) would pass them all.
    p.load(offsetof(seccomp_data, nr));
    p.op(BPF_JMP | BPF_JGE | BPF_K, 0x40000000 /* __X32_SYSCALL_BIT */, 0, 1);
    p.ret(enforce ? killProcess : (SECCOMP_RET_ERRNO | ENOSYS));
#endif

    if (!enforce) {
        // The audit handler's own calls.
        uint64_t ip = reinterpret_cast<uintptr_t>(twidget_sc_gadget_ip);
        p.load(offsetof(seccomp_data, instruction_pointer));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(ip), 0, 3);
        p.load(offsetof(seccomp_data, instruction_pointer) + 4);
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(ip >> 32), 0, 1);
        p.ret(SECCOMP_RET_ALLOW);
    }

    // ioctl: the commands of IOCTLS, and userfaultfd's by their type (0xAA: ART's GC, which takes new ones as the
    // kernel gets them); no other reaches a driver.
    {
        Program block;
        block.load(argLow(1));
        for (uint32_t command : IOCTLS) block.ifEqual(command, SECCOMP_RET_ALLOW);
        block.op(BPF_ALU | BPF_AND | BPF_K, 0x0000ff00);
        block.ifEqual(UFFDIO << 8, SECCOMP_RET_ALLOW);
        block.ret(noIoctl);
        p.load(offsetof(seccomp_data, nr));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_ioctl, 0, static_cast<uint8_t>(block.code.size()));
        p.code.insert(p.code.end(), block.code.begin(), block.code.end());
    }
    // A stays the call's number from here to the argument rules below.
    for (int nr : HOT_CALLS) p.ifEqual(static_cast<uint32_t>(nr), SECCOMP_RET_ALLOW);

    // process_vm_readv/writev on this process itself: libunwindstack reads its own memory so (MemoryLocal), when ART
    // dumps the threads' native stacks for an ANR or a crash. Any other process is what the rule is for.
    const uint32_t self = static_cast<uint32_t>(getpid());
    for (int nr : {__NR_process_vm_readv, __NR_process_vm_writev}) {
        p.load(offsetof(seccomp_data, nr));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, 5);
        p.load(argLow(0));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, self, 0, 3);
        p.load(argLow(0) + 4);
        p.op(BPF_JMP | BPF_JEQ | BPF_K, 0, 0, 1);
        p.ret(SECCOMP_RET_ALLOW);
    }

    p.load(offsetof(seccomp_data, nr));
    for (const Rule &rule : RULES) p.ifEqual(rule.nr, rule.kind == NO_PROC ? noProc : rule.kind == DENY ? denied : kill);

    // MSG_OOB in a send or a receive.
    for (const Flagged &call : OOB_CALLS) {
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(call.nr), 0, 4);
        p.load(argLow(call.flags));
        p.op(BPF_JMP | BPF_JSET | BPF_K, MSG_OOB, 0, 1);
        p.ret(denied);
        p.ret(SECCOMP_RET_ALLOW);
    }

#ifdef __NR_clone3
    // Its flags sit in memory the filter cannot read: bionic falls back to clone.
    p.ifEqual(__NR_clone3, SECCOMP_RET_ERRNO | ENOSYS);
#endif
    // clone: threads only, in no new namespace, with no bits above the flags (the kernel reads the low word; 32-bit
    // ABIs have no high word to check).
#if defined(__LP64__)
    p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_clone, 0, 8);  // past the 8 instructions below
#else
    p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_clone, 0, 5);  // past the 5 instructions below
#endif
#if defined(__LP64__)
    p.load(argHigh(0));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, 0, 1, 0);
    p.ret(noProc);
#endif
    p.load(argLow(0));
    p.op(BPF_JMP | BPF_JSET | BPF_K, CLONE_NEW_ANY, 2, 0);
    p.op(BPF_JMP | BPF_JSET | BPF_K, CLONE_THREAD, 0, 1);
    p.ret(SECCOMP_RET_ALLOW);
    p.ret(noProc);

#if defined(__NR_socket)
    // Sockets: AF_UNIX only (logd). SELinux and the missing inet group refuse the rest already. On every ABI, 32-bit x86
    // included (its direct calls since Linux 4.3; bionic there goes through socketcall, which the filter cannot read).
    for (int nr : {__NR_socket, __NR_socketpair}) {
        p.load(offsetof(seccomp_data, nr));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, 4);
        p.load(argLow(0));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, AF_UNIX, 0, 1);
        p.ret(SECCOMP_RET_ALLOW);
        p.ret(denied);
    }
#endif

#ifdef __NR_userfaultfd
    // userfaultfd: ART's concurrent mark-compact GC (Android 14+) uses it, user-mode faults only. Kernel-mode faults
    // are what makes it an exploit primitive (stalling the kernel mid-copy), and UFFD_USER_MODE_ONLY takes them away.
    p.load(offsetof(seccomp_data, nr));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_userfaultfd, 0, 4);
    p.load(argLow(0));
    p.op(BPF_JMP | BPF_JSET | BPF_K, 1 /* UFFD_USER_MODE_ONLY */, 0, 1);
    p.ret(SECCOMP_RET_ALLOW);
    p.ret(kill);
#endif

    p.ret(SECCOMP_RET_ALLOW);
    return p;
}

}  // namespace

// 0 when the filter is on; else the errno of the step that failed (the service then makes no session).
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetEngineService_installSeccomp(JNIEnv *, jclass,
        jboolean enforce, jboolean log) {
    // Set once the filter is on, never before: a call after a failed one tries again rather than report success.
    static std::atomic<bool> installed{false};
    static std::atomic_flag busy = ATOMIC_FLAG_INIT;
    if (installed.load()) return 0;
    if (busy.test_and_set()) return EBUSY;
    struct Release {
        ~Release() { busy.clear(); }
    } release;
    if (installed.load()) return 0;
    enforcing = enforce;
    if (!enforce) {
        struct sigaction action = {};
        action.sa_sigaction = onSigsys;
        action.sa_flags = SA_SIGINFO | SA_ONSTACK | SA_NODEFER;
        sigemptyset(&action.sa_mask);
        if (sigaction(SIGSYS, &action, &previous) != 0) {
            int error = errno;
            __android_log_print(ANDROID_LOG_ERROR, TAG, "no SIGSYS handler (%s): unfiltered", strerror(error));
            return error;
        }
    }
    if (prctl(PR_SET_NO_NEW_PRIVS, 1, 0, 0, 0) != 0) {
        int error = errno;
        __android_log_print(ANDROID_LOG_ERROR, TAG, "PR_SET_NO_NEW_PRIVS failed (%s): unfiltered", strerror(error));
        return error;
    }
    Program program = build(enforce);
    sock_fprog prog = {static_cast<unsigned short>(program.code.size()), program.code.data()};
    // TSYNC fails as a whole (no thread gets the filter) and names a thread it could not sync, e.g. one that is exiting:
    // tried again a few times before giving up.
    long result = -1;
    for (int attempt = 0; attempt < 5; attempt++) {
        result = syscall(__NR_seccomp, SECCOMP_SET_MODE_FILTER, SECCOMP_FILTER_FLAG_TSYNC, &prog);
        if (result <= 0) break;
        usleep(2000);
    }
    if (result != 0) {
        // -1 with errno (ENOSYS/EINVAL: no seccomp or no TSYNC), or the id of a thread that could not be synced.
        int error = result < 0 ? errno : ESRCH;
        __android_log_print(ANDROID_LOG_ERROR, TAG, "seccomp filter not installed (%s, %ld): unfiltered",
                strerror(error), result);
        return error;
    }
    installed.store(true);
    // One line a process is one a widget: private builds only. An audit filter always says it is one.
    if (log || !enforce)
        __android_log_print(ANDROID_LOG_INFO, TAG, "filter on: %s, %zu instructions, %s", enforce ? "enforce" : "audit",
                program.code.size(), killProcessAvailable() ? "kill process" : "trap (no KILL_PROCESS in this kernel)");
    if (!enforce) {
        pthread_t thread;
        if (pthread_create(&thread, nullptr, reporter, nullptr) == 0) pthread_detach(thread);
    }
    return 0;
}

// Debug builds: a few calls the filter refuses, with what came back, as a log line each. Audit: each also shows up as
// an "audit:" line, then gets the kernel's own answer (exec still EPERM).
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetEngineService_seccompSelfTest(JNIEnv *, jclass) {
    auto run = [](const char *what, long result) {
        int error = result < 0 ? errno : 0;
        __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: %s -> %ld (%s)", what, result, error ? strerror(error) : "ok");
    };
#if defined(__NR_socket)
    {
        long fd = syscall(__NR_socket, AF_INET, SOCK_STREAM, 0);
        run("socket(AF_INET)", fd);
        if (fd >= 0) close(static_cast<int>(fd));
    }
#endif
    run("execve(NULL)", syscall(__NR_execve, nullptr, nullptr, nullptr));
#ifdef __NR_splice
    run("splice(-1)", syscall(__NR_splice, -1, nullptr, -1, nullptr, 0, 0));  // EBADF without the rule
#endif
#ifdef __NR_sendto
    run("sendto(-1, MSG_OOB)", syscall(__NR_sendto, -1, nullptr, 0, MSG_OOB, nullptr, 0));  // EBADF without the rule
#endif
    {
        // A command that is not on the list, on a file that would answer it (its size: 0 for one of procfs).
        int fd = open("/proc/self/stat", O_RDONLY | O_CLOEXEC);
        if (fd >= 0) {
            long long size = 0;
            run("ioctl(FIOQSIZE)", ioctl(fd, FIOQSIZE, &size));
            close(fd);
        }
    }
    // Drivers the device's policy may let an app open: which do, for the record. Enforcing, a command to one (here
    // FastRPC's "get info") is answered by the filter and never reaches the driver; audit would pass it on, so none
    // is sent.
    for (const char *node : {"/dev/adsprpc-smd", "/dev/kgsl-3d0", "/dev/mali0"}) {
        int fd = open(node, O_RDONLY | O_CLOEXEC | O_NONBLOCK);
        int error = fd < 0 ? errno : 0;
        long command = 0;
        int commandError = 0;
        if (fd >= 0) {
            if (enforcing) {
                uint32_t info = 0;
                command = ioctl(fd, _IOWR('R', 8, uint32_t), &info);
                commandError = command < 0 ? errno : 0;
            }
            close(fd);
        }
        if (fd < 0) __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: open(%s) -> %s", node, strerror(error));
        else if (!enforcing) __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: open(%s) -> opens", node);
        else __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: open(%s) -> opens, a command -> %ld (%s)", node, command,
                    commandError ? strerror(commandError) : "ok");
    }
    if (enforcing) return;  // the rest kills the process when enforcing
    run("perf_event_open(NULL)", syscall(__NR_perf_event_open, nullptr, 0, -1, -1, 0));
#ifdef __NR_userfaultfd
    {
        long fd = syscall(__NR_userfaultfd, 0);
        run("userfaultfd(0)", fd);
        if (fd >= 0) close(static_cast<int>(fd));
    }
#endif
}
