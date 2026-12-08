// The widget engine process's own seccomp-bpf filter (WidgetEngineService#filter, before the first session), on top of
// SELinux isolated_app and the zygote's app filter: code that escapes the JavaScript engine or the renderer should find
// the client's binder (WidgetGate on its side) as its only way out, no way to start programs or processes,
// no file to write or create (from Android 10 none to open but the fonts the client's file gate hands over: the file
// broker below), no executable memory, and as little of the kernel's attack surface as possible.
//
// The filter is a list of what is allowed, and every call not on it is refused with ENOSYS. The list is what the engine
// processes call once the filter is on, found by tracing every call they made (the conformance set, the attack corpus,
// the stress kit, the hostile client, the pool and boot runners, on QuickJS and on Nova, on Android 6, 9, 13 and 16),
// and checked by running the same with the filter enforcing: a call refused in a way ART does not survive is on it.
// What can be done before the filter is: the process's threads are started (a process of one widget's starts them
// ahead; every process may start more after it, bionic's thread start alone), the bundles read, the time zone loaded,
// the log connected. ENOSYS, not a kill, for what is not on the list: a call some vendor's library makes elsewhere
// should fail the way it fails on an older kernel (bionic, Rust's std and most libraries take ENOSYS as "not here"),
// not take the widget down. Calls refused on purpose are named on the list too (REFUSE), so that the audit log reads;
// some are allowed only before Android 10 (OLD), in private builds (LOGS: the log is a way out that is not the
// client's) or in a process that starts threads (THREADS).
//
// Stricter rules. The calls nothing in an app process makes and exploits do (KILL) end the process, which the client
// restarts. Process creation and exec are refused (EPERM). A few calls the engine has no use for but a system library
// on some device might make (DENY: splice, kernel AIO, System V IPC, message queues, serving a socket, ...) are refused
// with EPERM. Some are allowed with some arguments only (build()): ioctl's commands, openat's flags (never to write),
// mmap's and mprotect's protection (never executable), tgkill's process (this one), prctl's option (a name), clone's
// flags (bionic's thread, and only where threads may start), userfaultfd's mode (user faults only), futex's operation
// (on the process's own futexes, no priority inheritance), madvise's advice.
//
// ioctl is the widest door a process has into the kernel: every driver whose node the device's policy lets an app
// open (on a Qualcomm phone the FastRPC one, /dev/adsprpc-smd) takes its commands there. The engine needs binder's, two
// of ashmem's before Android 10, and ART's on its userfaultfd. Those are let through by their exact numbers
// (userfaultfd's by their type, new ones come with ART's updates); every other command gets ENOTTY, what a file that
// does not know the command answers, before any driver sees it.
//
// Two modes. Enforce is the above. Audit: the same calls trap (SIGSYS), the unlisted ones as well; the handler records
// them, logged by a thread as one "TwidgetSeccomp" line per syscall number (an ioctl with its command, prctl with its
// option, openat with its path, an unlisted call as "not on the list"), and makes the call itself through an escape
// hatch the filter lets through (instruction_pointer at twidget_sc_gadget_ip), so nothing changes but the log: the way
// to see what a device's engine calls that the list lacks. Audit alone does not show what enforcing breaks: a refused
// call whose failure the caller does not survive is made there. Process creation, exec and a thread's start are
// refused (EPERM) even then: they cannot be redone from a signal handler. A trapped call from a thread that has SIGSYS
// blocked (a signal handler's, bionic's thread start) kills the process, the kernel resets the handler; the allowed
// calls and ioctls never trap, in either mode.
//
// The program: the architecture, the ioctl block, the hot calls (one comparison each), the calls whose arguments are
// looked at, then a binary search over the number ranges of the list, so that any other call is decided in about
// eight comparisons however long the list is.
//
// Needs SECCOMP_FILTER_FLAG_TSYNC (Linux 3.17; every device from Android 8): ART's threads exist before the service
// starts. A kernel without seccomp or TSYNC (ENOSYS, EINVAL: some Android 6/7 devices) gets no filter, and the service
// then makes no session (WidgetEngineService): no widgets there rather than widgets with the kernel open.
//
// SECCOMP_RET_KILL_PROCESS is Linux 4.14. An older kernel reads it as "kill the thread", which would leave the engine
// alive and stuck, so there the dangerous calls trap instead (SIGSYS, with no handler of ours: its default ends the
// process; code that took the handler over only gets its call refused).
//
// The list is by name; each ABI gets the numbers its headers have (the *64 and *_time64 variants, mmap2 and the *32
// identity calls of 32-bit ARM and x86, ARM's private cacheflush and set_tls, x86's set_thread_area and x86_64's
// arch_prctl). What the filter cannot narrow: 32-bit x86 reaches sockets through socketcall, whose arguments are in
// memory (bionic has no other path there), and openat's path (which files and nodes open is the device policy's;
// what can be done with a node is the ioctl rule's).

#include <jni.h>
#include <android/log.h>
#include <asm/unistd.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/android/binder.h>
#include <linux/ashmem.h>
#include <linux/audit.h>
#include <linux/filter.h>
#include <linux/futex.h>
#include <linux/seccomp.h>
#include <linux/stat.h>
#include <linux/userfaultfd.h>
#include <pthread.h>
#include <semaphore.h>
#include <sched.h>
#include <signal.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include <sys/epoll.h>
#include <sys/eventfd.h>
#include <time.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <sys/prctl.h>
#include <sys/resource.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <sys/sysmacros.h>
#include <sys/sysinfo.h>
#include <sys/timerfd.h>
#include <sys/utsname.h>
#include <ucontext.h>
#include <unistd.h>
#include <linux/limits.h>

#include <algorithm>
#include <atomic>
#include <map>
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
#ifdef __NR_mseal
#define TW_NR_mseal __NR_mseal
#else
#define TW_NR_mseal 462  // the same number on every architecture (Linux 6.10)
#endif
// openat's flags that write: to write only or to read and write, to create, to truncate, to append, a nameless file
// (O_TMPFILE without the O_DIRECTORY it carries).
#ifndef __O_TMPFILE
#define __O_TMPFILE (O_TMPFILE & ~O_DIRECTORY)
#endif
constexpr uint32_t OPEN_WRITES = O_WRONLY | O_RDWR | O_CREAT | O_TRUNC | O_APPEND | __O_TMPFILE;
// futex: the operations bionic, ART and Rust's std make on the process's own futexes (FUTEX_PRIVATE_FLAG; the clock
// flag aside): wait and wake, with a bitset or not, and ART's requeue of a condition's waiters; and a wait on a shared
// one (bionic waits so for a system property, which another process changes). Before Android 10 ART wakes and requeues
// shared ones too. Not the priority-inheritance operations, FUTEX_WAKE_OP or a shared wake from 10: the kernel's futex
// bugs were found there.
constexpr uint32_t FUTEX_OPS[] = {
    FUTEX_WAIT_PRIVATE, FUTEX_WAKE_PRIVATE, FUTEX_WAIT_BITSET_PRIVATE, FUTEX_WAKE_BITSET_PRIVATE,
    FUTEX_REQUEUE_PRIVATE, FUTEX_CMP_REQUEUE_PRIVATE, FUTEX_WAIT,
};
constexpr uint32_t FUTEX_OPS_OLD[] = {FUTEX_WAKE, FUTEX_CMP_REQUEUE};
constexpr int FUTEX_CALLS[] = {
    __NR_futex,
#ifdef __NR_futex_time64
    __NR_futex_time64,
#endif
};
// madvise: memory given back, by the allocators and ART's heaps (MADV_FREE from Android 10's scudo). No other advice
// (merging, fork's, hugepages, page-out, populating, ...): none is the engine's, and some had kernel bugs.
constexpr uint32_t MADVISE_ADVICE[] = {MADV_DONTNEED, MADV_FREE};
// The flags bionic's pthread_create passes to clone (the same since Android 5): a thread and nothing else.
constexpr uint32_t THREAD_CLONE = CLONE_VM | CLONE_FS | CLONE_FILES | CLONE_SIGHAND | CLONE_THREAD | CLONE_SYSVSEM |
        CLONE_SETTLS | CLONE_PARENT_SETTID | CLONE_CHILD_CLEARTID;
// fcntl (and fcntl64 on 32-bit ABIs): its command in the second argument.
constexpr int FCNTL_CALLS[] = {
    __NR_fcntl,
#ifdef __NR_fcntl64
    __NR_fcntl64,
#endif
};
// The calls that map memory, with its protection in the third argument.
constexpr int MAP_CALLS[] = {
#ifdef __NR_mmap
    __NR_mmap,
#endif
#ifdef __NR_mmap2
    __NR_mmap2,
#endif
    __NR_mprotect,
};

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

// Strictest first: a number listed twice gets the stricter kind.
enum Kind {
    KILL,     // never needed; enforce kills the process
    NO_PROC,  // process creation, exec: EPERM in both modes
    DENY,     // nothing the engine does; enforce answers EPERM
    REFUSE,   // not needed, named for the log: ENOSYS, as any call not on the list
    OLD,      // what the process needs before Android 10 (ALLOW there, REFUSE from 10)
    LOGS,     // the log (liblog's writes to logd): ALLOW in private builds, REFUSE in releases
    THREADS,  // a process that starts threads after the filter (every engine process): ALLOW there only
    ALLOW,    // what the process needs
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

    // What the process calls once the filter is on, and nothing else: every call of the engine processes was traced
    // (the conformance set, the attack corpus, the stress kit, the hostile client, the pool and boot runners, on QuickJS
    // and on Nova, on Android 6, 9 and 16), and the list is what they made, plus the few calls such a run cannot reach
    // that the process still needs, each said why. A thread's start and exit are in it only for a process that may
    // start threads, and the calls whose arguments are looked at are not here (build()): ioctl, mmap, mprotect,
    // openat, kill, tgkill, clone, userfaultfd, recvmsg, futex, madvise.
    // Memory (mmap, mprotect and madvise: build()).
    // mremap: ART's compacting GC moves its spaces with it. brk: some vendors' malloc grows its heap with it (Android 6
    // on a 3.10 kernel, the validator's first allocations), and refused it ends the process with SIGSEGV; the break
    // only moves the process's own heap, readable and writable, as mmap's anonymous memory does.
    R(munmap, ALLOW), R(membarrier, ALLOW), R(mremap, ALLOW), R(brk, ALLOW),
    // Descriptors the process has: what it reads and maps of a file it was given (openat: build()).
    R(close, ALLOW), R(read, ALLOW), R(write, ALLOW),
    R(lseek, ALLOW), R(fstat, ALLOW), R(pread64, ALLOW),
    // A file's status by its path: before Android 10 only; from 10 the file broker's (build()). HWUI looks at an updated
    // font's fs-verity bit with statx (/data/fonts) and ends the process when it cannot.
    R(statx, OLD),
    // A directory's entries: before Android 10 only. From 10 a path can be opened, never listed.
    R(getdents64, OLD),
    // The log, a way out that is not the client's: private builds only.
    R(writev, LOGS),
#if defined(__LP64__)
    R(newfstatat, OLD),
#else
    R(_llseek, ALLOW), R(fstat64, ALLOW), R(fstatat64, OLD),
#endif
    // Waiting (futex: build()) and time.
    R(epoll_pwait, ALLOW), R(nanosleep, ALLOW), R(clock_gettime, ALLOW), R(sched_yield, ALLOW),
    R(gettimeofday, ALLOW),  // where the vDSO does not answer it (MIUI)
    R(pselect6, OLD),
#if !defined(__LP64__)
    R(clock_gettime64, ALLOW), R(pselect6_time64, OLD),
#endif
    // The process and its threads (tgkill, to itself only, and prctl, a thread's name: build()). getpriority: ART
    // aborts the process when it fails as a native thread attaches to it.
    R(exit, ALLOW), R(exit_group, ALLOW), R(gettid, ALLOW), R(getpid, ALLOW), R(getuid, ALLOW), R(getrandom, ALLOW),
    R(setpriority, ALLOW), R(getpriority, ALLOW),
#if !defined(__LP64__)
    R(getuid32, ALLOW),
#endif
#if defined(__x86_64__)
    R(arch_prctl, ALLOW),  // the thread pointer
#endif
#if defined(__arm__)
    // The thread pointer, and the instruction cache after ART's JIT writes code (into the cache it mapped at start).
    {__ARM_NR_get_tls, "get_tls", ALLOW},
    {__ARM_NR_cacheflush, "cacheflush", ALLOW},
#endif
    // Signals: the kernel's own way back (refused, every signal would end the process), masks, handlers, the
    // alternate stack, and the wait of ART's signal catcher, which goes on after a request for the threads' stacks.
    R(rt_sigreturn, ALLOW), R(restart_syscall, ALLOW), R(rt_sigprocmask, ALLOW), R(sigaltstack, ALLOW),
    R(rt_sigtimedwait, ALLOW), R(rt_sigaction, ALLOW), R(faccessat, REFUSE), R(kill, REFUSE),
#if !defined(__LP64__)
    R(sigreturn, ALLOW), R(rt_sigtimedwait_time64, ALLOW),
#endif
#if defined(__i386__)
    R(socketcall, ALLOW),  // bionic's only way to recvmsg on 32-bit x86: the filter cannot read its arguments
#endif

    // Not needed by the process once the filter is on: refused as any call not on the list, named for the audit log.
    // A thread's start (set_robust_list, set_tid_address, the thread pointer of 32-bit ARM and x86) is allowed in
    // build() for a process that may start threads.
    R(msync, REFUSE), R(mlock, REFUSE), R(munlock, REFUSE), R(mlock2, REFUSE), R(mlockall, REFUSE),
    R(munlockall, REFUSE), R(mincore, REFUSE), R(memfd_create, REFUSE),
    {TW_NR_mseal, "mseal", REFUSE}, R(close_range, REFUSE), R(readv, REFUSE), R(pwrite64, REFUSE), R(preadv, REFUSE),
    R(pwritev, REFUSE), R(preadv2, REFUSE), R(pwritev2, REFUSE), R(sendfile, REFUSE),
    R(statfs, REFUSE), R(fstatfs, REFUSE), R(truncate, REFUSE), R(ftruncate, REFUSE), R(fallocate, REFUSE),
    R(readahead, REFUSE), R(faccessat2, REFUSE), R(readlinkat, REFUSE), R(mkdirat, REFUSE), R(unlinkat, REFUSE),
    R(renameat, REFUSE), R(renameat2, REFUSE), R(symlinkat, REFUSE), R(linkat, REFUSE), R(fchmod, REFUSE),
    R(fchmodat, REFUSE), R(utimensat, REFUSE), R(fsync, REFUSE), R(fdatasync, REFUSE), R(flock, REFUSE),
    R(dup, REFUSE), R(dup3, REFUSE), R(pipe2, REFUSE), R(getcwd, REFUSE), R(chdir, REFUSE),
    R(fchdir, REFUSE), R(umask, REFUSE), R(copy_file_range, REFUSE), R(getxattr, REFUSE), R(lgetxattr, REFUSE),
    R(fgetxattr, REFUSE), R(listxattr, REFUSE), R(llistxattr, REFUSE), R(flistxattr, REFUSE),
    R(inotify_init1, REFUSE), R(inotify_add_watch, REFUSE), R(inotify_rm_watch, REFUSE),
#if !defined(__aarch64__)
    R(open, REFUSE), R(stat, REFUSE), R(lstat, REFUSE), R(getdents, REFUSE), R(access, REFUSE), R(readlink, REFUSE),
    R(mkdir, REFUSE), R(unlink, REFUSE), R(rmdir, REFUSE), R(rename, REFUSE), R(symlink, REFUSE), R(link, REFUSE),
    R(chmod, REFUSE), R(dup2, REFUSE), R(pipe, REFUSE), R(inotify_init, REFUSE),
#endif
#if !defined(__LP64__)
    R(sendfile64, REFUSE), R(stat64, REFUSE), R(lstat64, REFUSE), R(statfs64, REFUSE), R(fstatfs64, REFUSE),
    R(truncate64, REFUSE), R(ftruncate64, REFUSE), R(utimensat_time64, REFUSE),
#endif
#if defined(__arm__)
    R(arm_fadvise64_64, REFUSE), R(sync_file_range2, REFUSE),
#else
    R(fadvise64, REFUSE), R(sync_file_range, REFUSE),
#endif
#if defined(__i386__)
    R(fadvise64_64, REFUSE),
#endif
    R(eventfd2, REFUSE), R(epoll_create1, REFUSE), R(epoll_ctl, REFUSE), R(epoll_pwait2, REFUSE), R(ppoll, REFUSE),
    R(signalfd4, REFUSE), R(timerfd_create, REFUSE), R(timerfd_settime, REFUSE), R(timerfd_gettime, REFUSE),
#if !defined(__aarch64__)
    R(eventfd, REFUSE), R(epoll_create, REFUSE), R(epoll_wait, REFUSE), R(poll, REFUSE), R(signalfd, REFUSE),
#endif
#if !defined(__LP64__)
    R(ppoll_time64, REFUSE), R(_newselect, REFUSE), R(timerfd_settime64, REFUSE), R(timerfd_gettime64, REFUSE),
#endif
#if defined(__x86_64__) || defined(__i386__)
    R(select, REFUSE),
#endif
    R(clock_getres, REFUSE), R(clock_nanosleep, REFUSE), R(times, REFUSE),
    R(getitimer, REFUSE), R(setitimer, REFUSE), R(timer_create, REFUSE), R(timer_settime, REFUSE),
    R(timer_gettime, REFUSE), R(timer_getoverrun, REFUSE), R(timer_delete, REFUSE),
#if !defined(__LP64__)
    R(clock_getres_time64, REFUSE), R(clock_nanosleep_time64, REFUSE), R(timer_settime64, REFUSE),
    R(timer_gettime64, REFUSE),
#endif
#if defined(__x86_64__) || defined(__i386__)
    R(time, REFUSE),
#endif
    R(getppid, REFUSE), R(geteuid, REFUSE), R(getgid, REFUSE), R(getegid, REFUSE), R(getresuid, REFUSE),
    R(getresgid, REFUSE), R(getgroups, REFUSE), R(getpgid, REFUSE), R(getsid, REFUSE), R(tkill, REFUSE),
    R(wait4, REFUSE), R(waitid, REFUSE), R(capget, REFUSE),
#if !defined(__LP64__)
    R(geteuid32, REFUSE), R(getgid32, REFUSE), R(getegid32, REFUSE), R(getresuid32, REFUSE), R(getresgid32, REFUSE),
    R(getgroups32, REFUSE),
#endif
#if !defined(__aarch64__)
    R(getpgrp, REFUSE),
#endif
    R(sched_getaffinity, REFUSE), R(sched_setaffinity, REFUSE), R(sched_setattr, REFUSE), R(sched_getattr, REFUSE),
    R(sched_get_priority_max, REFUSE), R(sched_get_priority_min, REFUSE), R(sched_rr_get_interval, REFUSE),
    R(sched_setparam, REFUSE), R(sched_getparam, REFUSE), R(sched_setscheduler, REFUSE),
    R(sched_getscheduler, REFUSE), R(ioprio_set, REFUSE), R(ioprio_get, REFUSE), R(getcpu, REFUSE),
    R(setrlimit, REFUSE), R(prlimit64, REFUSE), R(getrusage, REFUSE), R(sysinfo, REFUSE), R(uname, REFUSE),
#ifdef __NR_getrlimit
    R(getrlimit, REFUSE),
#endif
#if !defined(__LP64__)
    R(sched_rr_get_interval_time64, REFUSE), R(ugetrlimit, REFUSE),
#endif
    R(rt_sigsuspend, REFUSE), R(rt_sigpending, REFUSE), R(rt_sigqueueinfo, REFUSE), R(rt_tgsigqueueinfo, REFUSE),
    R(connect, REFUSE), R(getsockname, REFUSE), R(getpeername, REFUSE), R(setsockopt, REFUSE), R(getsockopt, REFUSE),
    R(shutdown, REFUSE),
    R(set_robust_list, THREADS), R(set_tid_address, THREADS),
#if defined(__arm__)
    {__ARM_NR_set_tls, "set_tls", THREADS},
#endif
#if defined(__i386__)
    R(set_thread_area, THREADS), R(get_thread_area, THREADS),
#endif
#ifdef __NR_socket
    R(socket, REFUSE), R(socketpair, REFUSE),
#endif
#ifdef __NR_sendto
    R(sendto, REFUSE),
#endif
#ifdef __NR_sendmsg
    R(sendmsg, REFUSE),
#endif
#ifdef __NR_sendmmsg
    R(sendmmsg, REFUSE),
#endif
#ifdef __NR_recvfrom
    R(recvfrom, REFUSE),
#endif
#ifdef __NR_recvmmsg
    R(recvmmsg, REFUSE),
#endif
#ifdef __NR_recvmmsg_time64
    R(recvmmsg_time64, REFUSE),
#endif

    // Refused on purpose, the same as any call not on the list: identity and credentials (an isolated process has
    // none to change), process groups, writing extended attributes, ownership, flushing whole file systems, more
    // seccomp filters, introspection of other threads, and calls the process never makes that only add kernel
    // surface (rseq, protection keys, landlock, futex_waitv, openat2, ...).
    R(personality, REFUSE), R(capset, REFUSE), R(setuid, REFUSE), R(setgid, REFUSE), R(setreuid, REFUSE),
    R(setregid, REFUSE), R(setresuid, REFUSE), R(setresgid, REFUSE), R(setfsuid, REFUSE), R(setfsgid, REFUSE),
    R(setgroups, REFUSE), R(setpgid, REFUSE), R(setsid, REFUSE), R(setxattr, REFUSE), R(lsetxattr, REFUSE),
    R(fsetxattr, REFUSE), R(removexattr, REFUSE), R(lremovexattr, REFUSE), R(fremovexattr, REFUSE),
    R(fchown, REFUSE), R(fchownat, REFUSE), R(sync, REFUSE), R(syncfs, REFUSE), R(rseq, REFUSE),
    R(get_robust_list, REFUSE), R(seccomp, REFUSE), R(openat2, REFUSE), R(get_mempolicy, REFUSE),
    R(pkey_mprotect, REFUSE), R(pkey_alloc, REFUSE), R(pkey_free, REFUSE), R(futex_waitv, REFUSE),
    R(landlock_create_ruleset, REFUSE), R(landlock_add_rule, REFUSE), R(landlock_restrict_self, REFUSE),
    R(cachestat, REFUSE), R(map_shadow_stack, REFUSE),
#if !defined(__LP64__)
    R(setuid32, REFUSE), R(setgid32, REFUSE), R(setreuid32, REFUSE), R(setregid32, REFUSE), R(setresuid32, REFUSE),
    R(setresgid32, REFUSE), R(setfsuid32, REFUSE), R(setfsgid32, REFUSE), R(setgroups32, REFUSE),
    R(chown32, REFUSE), R(lchown32, REFUSE), R(fchown32, REFUSE), R(sigaction, REFUSE), R(sigprocmask, REFUSE),
    R(sigsuspend, REFUSE), R(sigpending, REFUSE),
#endif
#if !defined(__aarch64__)
    R(chown, REFUSE), R(lchown, REFUSE), R(utimes, REFUSE), R(futimesat, REFUSE), R(pause, REFUSE),
#endif
#if defined(__x86_64__) || defined(__i386__)
    R(utime, REFUSE), R(alarm, REFUSE),
#endif
#if defined(__i386__)
    R(signal, REFUSE),
#endif
};
#undef R

// The ioctl commands let through, by their numbers (the low word of the argument, as the kernel reads it): the ones the
// traced runs made.
const uint32_t IOCTLS[] = {
    // Binder, the process's only way out (WidgetGate on the client's side): every call to and from the client.
    // WRITE_READ in both sizes a 32-bit process may use (the binder protocol with 32-bit sizes on old kernels, 64-bit
    // since), and a binder thread that leaves the pool.
    static_cast<uint32_t>(_IOWR('b', 1, char[48])),
#if !defined(__LP64__)
    static_cast<uint32_t>(_IOWR('b', 1, char[24])),
#endif
    static_cast<uint32_t>(BINDER_THREAD_EXIT),
};
// Before Android 10 only.
const uint32_t IOCTLS_OLD[] = {
    // Ashmem: a parcel's large blobs go through a region made with these.
    static_cast<uint32_t>(ASHMEM_SET_NAME),
    static_cast<uint32_t>(ASHMEM_SET_SIZE),
    // Android 6's bionic asks the kernel's random pool how full it is.
    static_cast<uint32_t>(_IOR('R', 0x00, int)),  // RNDGETENTCNT
};

// The ioctl rule's jumps are one byte: the block is two instructions a command and four more.
static_assert(sizeof(IOCTLS) / sizeof(IOCTLS[0]) + sizeof(IOCTLS_OLD) / sizeof(IOCTLS_OLD[0]) <= 120,
        "too many ioctl commands for one block");

// Calls that take MSG_* flags, and in which argument: MSG_OOB (out-of-band data, on AF_UNIX since Linux 5.15, a bug
// source since) is refused.
struct Flagged {
    int nr;
    const char *name;
    int flags;
};
const Flagged OOB_CALLS[] = {
    // Before Android 10 (seen on Android 6): a receive on a socket the process has from before the filter.
#ifdef __NR_recvmsg
    {__NR_recvmsg, "recvmsg", 2},
#endif
};

// Allowed calls a running engine makes all the time: answered first, before the argument rules and the search.
const int HOT_CALLS[] = {
    __NR_read,
    __NR_write,
    __NR_writev,
    __NR_epoll_pwait,
    __NR_sched_yield,
    __NR_munmap,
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
// The process may start threads (the filter's `threads`).
bool threadsAllowed;
// Before Android 10 (the filter's `sdk`), and a private build (its `log`): what the OLD and LOGS kinds allow.
bool oldAndroid, logsAllowed;

bool allowedHere(Kind kind) {
    return kind == ALLOW || (kind == OLD && oldAndroid) || (kind == LOGS && logsAllowed) || (kind == THREADS && threadsAllowed);
}
// Our traps carry this in SECCOMP_RET_DATA (si_errno): SIGSYS also comes from the zygote's own app filter, whose calls
// go to the handler that was there before (debuggerd's), as without ours.
constexpr uint32_t TRAP_DATA = 0x5eed;
struct sigaction previous;

// What the handler saw, async-signal-safe: the first SIZE different keys (syscall numbers, ioctl commands; any value,
// ARM's private calls are above 0xf0000), each with a count.
template <int SIZE>
struct Seen {
    std::atomic<uint32_t> keys[SIZE], counts[SIZE];
    void note(uint32_t key) {
        key += 1;  // 0 marks a free slot
        for (int i = 0; i < SIZE; i++) {
            uint32_t seen = keys[i].load(std::memory_order_relaxed);
            if (seen == 0 && keys[i].compare_exchange_strong(seen, key, std::memory_order_relaxed)) seen = key;
            if (seen == key) {
                counts[i].fetch_add(1, std::memory_order_relaxed);
                return;
            }
        }
    }
};
// Calls the filter trapped, and those the system's filter then refused as well; the ioctl commands not let through.
Seen<256> trapped, systemBlocked;
// Audit: the paths of the opens it trapped, the first PATHS different ones (copied in the handler, logged by the
// reporter): what the process would read once the filter is on.
constexpr int PATHS = 64;
struct {
    std::atomic<int> used{0};
    char path[PATHS][128];
} opened;
void noteOpen(const char *path) {
    int n = std::min(opened.used.load(std::memory_order_relaxed), PATHS);
    for (int i = 0; i < n; i++)
        if (strncmp(opened.path[i], path, sizeof(opened.path[i]) - 1) == 0) return;
    int slot = opened.used.fetch_add(1, std::memory_order_relaxed);
    if (slot < PATHS) strlcpy(opened.path[slot], path, sizeof(opened.path[slot]));
}
Seen<64> ioctls;
Seen<16> prctlOptions, futexOps, madviseAdvice, cloneFlags;

const Rule *ruleOf(int nr) {
    for (const Rule &rule : RULES)
        if (rule.nr == nr) return &rule;
    return nullptr;
}

const char *nameOf(int nr) {
    if (const Rule *rule = ruleOf(nr)) return rule->name;
#ifdef __NR_socket
    if (nr == __NR_socket) return "socket";
#endif
#ifdef __NR_socketpair
    if (nr == __NR_socketpair) return "socketpair";
#endif
    if (nr == __NR_clone) return "clone";
    if (nr == __NR_ioctl) return "ioctl";
    if (nr == __NR_openat) return "openat";
    if (nr == __NR_tgkill) return "tgkill";
    if (nr == __NR_prctl) return "prctl";
    if (nr == __NR_fcntl) return "fcntl";
    if (nr == __NR_madvise) return "madvise";
    if (nr == __NR_futex) return "futex";
#ifdef __NR_futex_time64
    if (nr == __NR_futex_time64) return "futex_time64";
#endif
    if (nr == __NR_mprotect) return "mprotect";
#ifdef __NR_mmap
    if (nr == __NR_mmap) return "mmap";
#endif
#ifdef __NR_mmap2
    if (nr == __NR_mmap2) return "mmap2";
#endif
    for (const Flagged &call : OOB_CALLS)
        if (call.nr == nr) return call.name;
#ifdef __NR_userfaultfd
    if (nr == __NR_userfaultfd) return "userfaultfd";
#endif
#ifdef __NR_clone3
    if (nr == __NR_clone3) return "clone3";
#endif
    return "?";
}

// What enforce does with a call that traps in audit, for the log.
const char *verdictOf(int nr) {
    const Rule *rule = ruleOf(nr);
    if (!rule) {
        if (nr == __NR_ioctl) return "ioctl off the list: ENOTTY";
        if (nr == __NR_clone) return threadsAllowed ? "not bionic's thread: EPERM" : "no new thread: ENOSYS";
        if (nr == __NR_openat) return "opened to write: EPERM";
        if (nr == __NR_tgkill) return "another process: EPERM";
        if (nr == __NR_prctl) return "an option off the list: ENOSYS";
        for (int fcntl : FCNTL_CALLS)
            if (nr == fcntl) return "a command off the list: ENOSYS";
        if (nr == __NR_madvise) return "advice off the list: EINVAL";
        for (int futex : FUTEX_CALLS)
            if (nr == futex) return "an operation off the list: ENOSYS";
        for (int map : MAP_CALLS)
            if (nr == map) return oldAndroid ? "allowed" : "executable memory: EPERM";
#ifdef __NR_userfaultfd
        if (nr == __NR_userfaultfd) return "kernel-mode faults: kill";
#endif
        for (const Flagged &call : OOB_CALLS)
            if (call.nr == nr) return "MSG_OOB: EPERM";
#ifdef __NR_socket
        if (nr == __NR_socket || nr == __NR_socketpair) return "not AF_UNIX: EPERM";
#endif
        return "not on the list: ENOSYS";
    }
    switch (rule->kind) {
        case KILL: return "kill";
        case NO_PROC: return "no process: EPERM";
        case DENY: return "denied: EPERM";
        case REFUSE: return "refused: ENOSYS";
        case OLD:
        case LOGS:
        case THREADS:
        case ALLOW: break;
    }
    return allowedHere(rule->kind) ? "allowed" : "refused here: ENOSYS";
}

bool noProcess(int nr) {
    if (const Rule *rule = ruleOf(nr)) return rule->kind == NO_PROC;
    return nr == __NR_clone;  // only a clone that is not bionic's thread traps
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


// The file broker, from Android 10. The process opens no file and looks at none by its path itself: openat and the
// stat calls by path trap (BROKER_DATA), and the handler has the broker thread ask the client's file gate
// (WidgetFileGate) over binder, which opens a file under the system's font directories read-only and hands the
// descriptor back, or answers stat of one; any other path is refused there. The broker is started before the filter
// and talks to the client through libbinder_ndk (no Java: a thread waiting in the handler may hold what ART needs).
// Code that escapes can ask the gate itself, through the broker or binder: it gets what the gate's paths allow, the
// fonts. Calls with a descriptor (read, fstat, mmap of the descriptor) stay the process's own.
constexpr uint32_t BROKER_DATA = 0xf11e;
namespace broker {
// libbinder_ndk's calls (Android 10), looked up before the filter: the library is not loaded once it is on.
struct AIBinder;
struct AParcel;
struct AIBinder_Class;
using ByteAllocator = bool (*)(void *, int32_t, int8_t **);
struct Api {
    AIBinder *(*fromJavaBinder)(JNIEnv *, jobject);
    AIBinder_Class *(*defineClass)(const char *, void *(*)(void *), void (*)(void *),
            int32_t (*)(AIBinder *, uint32_t, const AParcel *, AParcel *));
    bool (*associateClass)(AIBinder *, const AIBinder_Class *);
    int32_t (*prepareTransaction)(AIBinder *, AParcel **);
    int32_t (*transact)(AIBinder *, uint32_t, AParcel **, AParcel **, uint32_t);
    int32_t (*writeInt32)(AParcel *, int32_t);
    int32_t (*writeByteArray)(AParcel *, const int8_t *, int32_t);
    int32_t (*readInt32)(const AParcel *, int32_t *);
    int32_t (*readByteArray)(const AParcel *, void *, ByteAllocator);
    int32_t (*readParcelFileDescriptor)(const AParcel *, int *);
    void (*deleteParcel)(AParcel *);
} api;
// WidgetFileGate's descriptor and calls.
constexpr const char *DESCRIPTOR = "org.telegram.utils.twidget.WidgetFileGate";
constexpr uint32_t OPEN = 1, STAT = 2;
// STAT's kinds: the struct of newfstatat (fstatat64 on 32-bit ABIs; bionic's struct stat on each), statx's.
constexpr int32_t STAT_STAT = 0, STAT_STATX = 1;

bool available;
std::atomic<AIBinder *> gate{nullptr};
std::atomic<int> gateSet{0};
int brokerTid;
// One call at a time: `lock` (0 free, 1 taken, 2 taken and waited for), `phase` (0 idle, 1 asked, 2 answered).
std::atomic<int> lock{0}, phase{0};
struct {
    uint32_t call;
    char path[PATH_MAX];
    int32_t flags, kind;
    uint32_t mask;
    long result;
    int8_t out[256];
    int32_t outLength;
} request;

long futex(std::atomic<int> *word, int op, int value, const timespec *timeout = nullptr) {
    return syscall(__NR_futex, reinterpret_cast<int *>(word), op, value, timeout, nullptr, 0);
}

void acquire() {
    int seen = 0;
    if (lock.compare_exchange_strong(seen, 1)) return;
    if (seen != 2) seen = lock.exchange(2);
    while (seen != 0) {
        futex(&lock, FUTEX_WAIT_PRIVATE, 2);
        seen = lock.exchange(2);
    }
}

void release() {
    if (lock.exchange(0) == 2) futex(&lock, FUTEX_WAKE_PRIVATE, 1);
}

bool allocate(void *, int32_t length, int8_t **buffer) {
    if (length < 0 || length > static_cast<int32_t>(sizeof(request.out))) return false;
    request.outLength = length;
    *buffer = request.out;
    return true;
}

// The broker thread's part: the gate's answer to `request`.
long ask() {
    // The client hands the gate over right after the bind (IWidgetEngine#files); a call before that waits for it.
    for (int waited = 0; !gate.load() && waited < 30; waited++) {
        timespec step = {0, 100 * 1000 * 1000};
        futex(&gateSet, FUTEX_WAIT_PRIVATE, 0, &step);
    }
    AIBinder *binder = gate.load();
    if (!binder) return -EACCES;
    AParcel *in = nullptr, *out = nullptr;
    if (api.prepareTransaction(binder, &in) != 0) return -EACCES;
    api.writeByteArray(in, reinterpret_cast<const int8_t *>(request.path), static_cast<int32_t>(strlen(request.path)));
    api.writeInt32(in, request.flags);
    if (request.call == STAT) {
        api.writeInt32(in, request.kind);
        api.writeInt32(in, static_cast<int32_t>(request.mask));
    }
    if (api.transact(binder, request.call, &in, &out, 0) != 0) return -EACCES;
    int32_t error = EACCES;
    long result = -EACCES;
    if (api.readInt32(out, &error) == 0) {
        if (error != 0) {
            result = -error;
        } else if (request.call == OPEN) {
            int fd = -1;
            result = api.readParcelFileDescriptor(out, &fd) == 0 && fd >= 0 ? fd : -EACCES;
        } else {
            request.outLength = 0;
            result = api.readByteArray(out, nullptr, allocate) == 0 ? 0 : -EACCES;
        }
    }
    api.deleteParcel(out);
    return result;
}

void *serveLoop(void *) {
    brokerTid = static_cast<int>(syscall(__NR_gettid));
    prctl(PR_SET_NAME, "widget-files", 0, 0, 0);
    for (;;) {
        int seen = phase.load();
        if (seen != 1) {
            futex(&phase, FUTEX_WAIT_PRIVATE, seen);
            continue;
        }
        request.result = ask();
        phase.store(2);
        futex(&phase, FUTEX_WAKE_PRIVATE, INT32_MAX);
    }
    return nullptr;
}

// Before the filter: the library's calls and the broker's thread. False where there is no libbinder_ndk.
bool start() {
    void *library = dlopen("libbinder_ndk.so", RTLD_NOW);
    if (!library) return false;
    bool all = true;
    auto get = [&](auto &slot, const char *name) {
        slot = reinterpret_cast<std::remove_reference_t<decltype(slot)>>(dlsym(library, name));
        all &= slot != nullptr;
    };
    get(api.fromJavaBinder, "AIBinder_fromJavaBinder");
    get(api.defineClass, "AIBinder_Class_define");
    get(api.associateClass, "AIBinder_associateClass");
    get(api.prepareTransaction, "AIBinder_prepareTransaction");
    get(api.transact, "AIBinder_transact");
    get(api.writeInt32, "AParcel_writeInt32");
    get(api.writeByteArray, "AParcel_writeByteArray");
    get(api.readInt32, "AParcel_readInt32");
    get(api.readByteArray, "AParcel_readByteArray");
    get(api.readParcelFileDescriptor, "AParcel_readParcelFileDescriptor");
    get(api.deleteParcel, "AParcel_delete");
    if (!all) return false;
    pthread_t thread;
    if (pthread_create(&thread, nullptr, serveLoop, nullptr) != 0) return false;
    pthread_detach(thread);
    available = true;
    return true;
}

// The handler's part, on the trapping thread: the call through the broker, its answer copied where the caller wants it.
long call(uint32_t kind, const char *path, int32_t flags, int32_t statKind, uint32_t mask, void *out, size_t outSize) {
    if (static_cast<int>(syscall(__NR_gettid)) == brokerTid || !available) return -EACCES;
    if (!path) return -EFAULT;
    size_t length = strnlen(path, PATH_MAX);
    if (length >= PATH_MAX) return -ENAMETOOLONG;
    if (length == 0) return -ENOENT;
    if (path[0] != '/') return -EACCES;  // relative to a directory: the gate takes whole paths only
    acquire();
    request.call = kind;
    memcpy(request.path, path, length + 1);
    request.flags = flags;
    request.kind = statKind;
    request.mask = mask;
    phase.store(1);
    futex(&phase, FUTEX_WAKE_PRIVATE, INT32_MAX);
    for (int seen; (seen = phase.load()) != 2;) futex(&phase, FUTEX_WAIT_PRIVATE, seen);
    long result = request.result;
    if (result == 0 && out) {
        if (static_cast<size_t>(request.outLength) != outSize) result = -EIO;
        else memcpy(out, request.out, outSize);
    }
    phase.store(0);
    release();
    return result;
}

// A descriptor's status as bionic's struct stat. The 32-bit ABIs' struct stat is the kernel's stat64, filled by fstat64:
// their old fstat fills another struct, and the zygote's app filter traps it (a SIGSYS that is not ours, the end of
// the process).
long statOfDescriptor(int fd, struct stat *st) {
#if defined(__NR_fstat64)
    return syscall(__NR_fstat64, fd, st) == 0 ? 0 : -errno;
#else
    return syscall(__NR_fstat, fd, st) == 0 ? 0 : -errno;
#endif
}

// statx of a descriptor (an empty path with AT_EMPTY_PATH), from its fstat: no path, no broker.
long statxOfDescriptor(int fd, void *buffer) {
    struct stat st = {};
    if (long error = statOfDescriptor(fd, &st)) return error;
    struct statx sx = {};
    sx.stx_mask = STATX_BASIC_STATS;
    sx.stx_blksize = static_cast<uint32_t>(st.st_blksize);
    sx.stx_nlink = static_cast<uint32_t>(st.st_nlink);
    sx.stx_uid = st.st_uid;
    sx.stx_gid = st.st_gid;
    sx.stx_mode = static_cast<uint16_t>(st.st_mode);
    sx.stx_ino = st.st_ino;
    sx.stx_size = static_cast<uint64_t>(st.st_size);
    sx.stx_blocks = static_cast<uint64_t>(st.st_blocks);
    sx.stx_atime = {st.st_atim.tv_sec, static_cast<uint32_t>(st.st_atim.tv_nsec), 0};
    sx.stx_mtime = {st.st_mtim.tv_sec, static_cast<uint32_t>(st.st_mtim.tv_nsec), 0};
    sx.stx_ctime = {st.st_ctim.tv_sec, static_cast<uint32_t>(st.st_ctim.tv_nsec), 0};
    sx.stx_dev_major = major(st.st_dev);
    sx.stx_dev_minor = minor(st.st_dev);
    sx.stx_rdev_major = major(st.st_rdev);
    sx.stx_rdev_minor = minor(st.st_rdev);
    memcpy(buffer, &sx, sizeof(sx));
    return 0;
}

// A trapped call the broker answers: openat, newfstatat (fstatat64), statx.
long serve(long nr, const long *a) {
    if (nr == __NR_openat) return call(OPEN, reinterpret_cast<const char *>(a[1]), static_cast<int32_t>(a[2]), 0, 0, nullptr, 0);
#if defined(__NR_newfstatat)
    if (nr == __NR_newfstatat) {
#else
    if (nr == __NR_fstatat64) {
#endif
        const char *path = reinterpret_cast<const char *>(a[1]);
        if (path && !path[0] && (a[3] & AT_EMPTY_PATH)) return statOfDescriptor(static_cast<int>(a[0]), reinterpret_cast<struct stat *>(a[2]));
        return call(STAT, path, static_cast<int32_t>(a[3]), STAT_STAT, 0, reinterpret_cast<void *>(a[2]), sizeof(struct stat));
    }
    if (nr == __NR_statx) {
        const char *path = reinterpret_cast<const char *>(a[1]);
        if (path && !path[0] && (a[2] & AT_EMPTY_PATH)) return statxOfDescriptor(static_cast<int>(a[0]), reinterpret_cast<void *>(a[4]));
        return call(STAT, path, static_cast<int32_t>(a[2]), STAT_STATX, static_cast<uint32_t>(a[3]),
                reinterpret_cast<void *>(a[4]), sizeof(struct statx));
    }
    return -ENOSYS;
}

int32_t noTransact(AIBinder *, uint32_t, const AParcel *, AParcel *) { return -74; /* STATUS_UNKNOWN_TRANSACTION */ }
}  // namespace broker

// The trapped call's arguments, from the registers.
void argumentsOf(void *context, long *a) {
    auto *uc = static_cast<ucontext_t *>(context);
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
}

// Wakes the reporter (sem_post is async-signal-safe): a process may live for less than a second, a widget's test.
sem_t wake;
// SIGSYS that is not ours (the zygote's app filter), counted for the reporter: logging is not async-signal-safe.
std::atomic<uint32_t> foreignTraps;

void onSigsys(int signal, siginfo_t *info, void *context) {
    if (info->si_errno == static_cast<int>(BROKER_DATA) && info->si_call_addr != static_cast<void *>(twidget_sc_gadget_ip)) {
        int saved = errno;
        long a[6];
        argumentsOf(context, a);
        if (!enforcing && info->si_syscall == __NR_openat && a[1]) noteOpen(reinterpret_cast<const char *>(a[1]));
        setResult(context, broker::serve(info->si_syscall, a));
        errno = saved;
        return;
    }
    // Our own call, redone in the audit handler (SA_NODEFER brings it here): the system's filter refuses it too, and
    // stacked filters report the newest one's data, ours. Without our filter the original call would have hit the
    // system's trap; the engine gets ENOSYS instead, and the log says so.
    if (info->si_call_addr == static_cast<void *>(twidget_sc_gadget_ip)) {
        systemBlocked.note(static_cast<uint32_t>(info->si_syscall));
        sem_post(&wake);
        setResult(context, -ENOSYS);
        return;
    }
    if (info->si_errno != static_cast<int>(TRAP_DATA)) {
        foreignTraps.fetch_add(1, std::memory_order_relaxed);
        if (!enforcing) sem_post(&wake);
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
    long nr = info->si_syscall, a[6];
    argumentsOf(context, a);
    trapped.note(static_cast<uint32_t>(nr));
    sem_post(&wake);
    if (nr == __NR_ioctl) ioctls.note(static_cast<uint32_t>(a[1]));
    if (nr == __NR_openat && a[1]) noteOpen(reinterpret_cast<const char *>(a[1]));
    if (nr == __NR_prctl) prctlOptions.note(static_cast<uint32_t>(a[0]));
    if (nr == __NR_madvise) madviseAdvice.note(static_cast<uint32_t>(a[2]));
    if (nr == __NR_clone) cloneFlags.note(static_cast<uint32_t>(a[0]));
    for (int futex : FUTEX_CALLS)
        if (nr == futex) futexOps.note(static_cast<uint32_t>(a[1]));
    long result = noProcess(static_cast<int>(nr)) ? -EPERM : twidget_sc_gadget(nr, a[0], a[1], a[2], a[3], a[4], a[5]);
    setResult(context, result);
    errno = saved;
}

// Logs what the handler recorded as soon as it is woken: a line the first time a syscall number (an ioctl command) traps,
// with what enforce would do and how often it came so far, so that a device's run reads as the list of misses.
void *reporter(void *) {
    static bool logged[256], loggedBlocked[256], loggedIoctls[64], loggedOptions[16], loggedValues[3][16];
    static uint32_t loggedForeign;
    static int loggedOpens;
    for (;;) {
        while (sem_wait(&wake) != 0) {
        }
        for (int n = std::min(opened.used.load(std::memory_order_relaxed), PATHS); loggedOpens < n; loggedOpens++)
            __android_log_print(ANDROID_LOG_WARN, TAG, "audit: openat %s", opened.path[loggedOpens]);
        uint32_t foreign = foreignTraps.load(std::memory_order_relaxed);
        if (foreign != loggedForeign) {
            __android_log_print(ANDROID_LOG_ERROR, TAG, "foreign SIGSYS (the system filter's), x%u", foreign);
            loggedForeign = foreign;
        }
        for (int i = 0; i < 256; i++) {
            uint32_t key = trapped.keys[i].load(std::memory_order_relaxed);
            if (key && !logged[i]) {
                int nr = static_cast<int>(key - 1);
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: %s (%d), %s, x%u", nameOf(nr), nr, verdictOf(nr),
                        trapped.counts[i].load(std::memory_order_relaxed));
                logged[i] = true;
            }
            key = systemBlocked.keys[i].load(std::memory_order_relaxed);
            if (key && !loggedBlocked[i]) {
                int nr = static_cast<int>(key - 1);
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: %s (%d) refused by the system filter too", nameOf(nr), nr);
                loggedBlocked[i] = true;
            }
        }
        for (int i = 0; i < 16; i++) {
            uint32_t key = prctlOptions.keys[i].load(std::memory_order_relaxed);
            if (key && !loggedOptions[i]) {
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: prctl option %u (0x%x)", key - 1, key - 1);
                loggedOptions[i] = true;
            }
        }
        const struct {
            Seen<16> &seen;
            const char *what;
        } values[] = {{futexOps, "futex op"}, {madviseAdvice, "madvise advice"}, {cloneFlags, "clone flags"}};
        for (int v = 0; v < 3; v++) {
            for (int i = 0; i < 16; i++) {
                uint32_t key = values[v].seen.keys[i].load(std::memory_order_relaxed);
                if (key && !loggedValues[v][i]) {
                    __android_log_print(ANDROID_LOG_WARN, TAG, "audit: %s %u (0x%x) x%u", values[v].what, key - 1, key - 1,
                            values[v].seen.counts[i].load(std::memory_order_relaxed));
                    loggedValues[v][i] = true;
                }
            }
        }
        for (int i = 0; i < 64; i++) {
            uint32_t key = ioctls.keys[i].load(std::memory_order_relaxed);
            if (key && !loggedIoctls[i]) {
                uint32_t command = key - 1;
                __android_log_print(ANDROID_LOG_WARN, TAG, "audit: ioctl 0x%08x (type 0x%02x, nr %u) x%u", command,
                        (command >> 8) & 0xff, command & 0xff, ioctls.counts[i].load(std::memory_order_relaxed));
                loggedIoctls[i] = true;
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
// Asked before the filter is on: seccomp is not on the list.
bool killProcessAvailable() {
    uint32_t action = SECCOMP_RET_KILL_PROCESS;
    return syscall(__NR_seccomp, 2 /* SECCOMP_GET_ACTION_AVAIL */, 0, &action) == 0;
}

// The list's numbers as ranges, [start, next start) with one action each, from 0 to 2^32 (the default in the gaps).
struct Range {
    uint32_t start, action;
};

// A binary search over the ranges, with the call's number in A: a comparison a level, a return at each leaf.
void search(Program &p, const std::vector<Range> &ranges, size_t from, size_t to) {
    if (to - from == 1) {
        p.ret(ranges[from].action);
        return;
    }
    size_t mid = (from + to) / 2;
    Program left;
    search(left, ranges, from, mid);
    if (left.code.size() <= 255) {
        p.op(BPF_JMP | BPF_JGE | BPF_K, ranges[mid].start, static_cast<uint8_t>(left.code.size()), 0);
    } else {
        // Past what a conditional jump reaches: through an unconditional one.
        p.op(BPF_JMP | BPF_JGE | BPF_K, ranges[mid].start, 0, 1);
        p.op(BPF_JMP | BPF_JA, static_cast<uint32_t>(left.code.size()));
    }
    p.code.insert(p.code.end(), left.code.begin(), left.code.end());
    search(p, ranges, mid, to);
}

Program build(bool enforce, bool killAvailable, bool threads) {
    const uint32_t trap = SECCOMP_RET_TRAP | TRAP_DATA;
    const uint32_t killProcess = killAvailable ? SECCOMP_RET_KILL_PROCESS : static_cast<uint32_t>(SECCOMP_RET_TRAP);
    const uint32_t kill = enforce ? killProcess : trap;
    const uint32_t noProc = enforce ? (SECCOMP_RET_ERRNO | EPERM) : trap;
    const uint32_t denied = enforce ? (SECCOMP_RET_ERRNO | EPERM) : trap;
    const uint32_t noIoctl = enforce ? (SECCOMP_RET_ERRNO | ENOTTY) : trap;
    const uint32_t unlisted = enforce ? (SECCOMP_RET_ERRNO | ENOSYS) : trap;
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
        if (oldAndroid)
            for (uint32_t command : IOCTLS_OLD) block.ifEqual(command, SECCOMP_RET_ALLOW);
        block.op(BPF_ALU | BPF_AND | BPF_K, 0x0000ff00);
        block.ifEqual(UFFDIO << 8, SECCOMP_RET_ALLOW);
        block.ret(noIoctl);
        p.load(offsetof(seccomp_data, nr));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_ioctl, 0, static_cast<uint8_t>(block.code.size()));
        p.code.insert(p.code.end(), block.code.begin(), block.code.end());
    }
    // futex, the hottest call: the operations of FUTEX_OPS, the clock flag aside; another gets ENOSYS, what a kernel
    // without it answers. (Audit traps it: from a thread with every signal blocked that ends the process, a miss too.)
    {
        Program block;
        block.load(argLow(1));
        block.op(BPF_ALU | BPF_AND | BPF_K, ~static_cast<uint32_t>(FUTEX_CLOCK_REALTIME));
        for (uint32_t op : FUTEX_OPS) block.ifEqual(op, SECCOMP_RET_ALLOW);
        if (oldAndroid)
            for (uint32_t op : FUTEX_OPS_OLD) block.ifEqual(op, SECCOMP_RET_ALLOW);
        block.ret(unlisted);
        p.load(offsetof(seccomp_data, nr));
        for (int nr : FUTEX_CALLS) {
            p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, static_cast<uint8_t>(block.code.size()));
            p.code.insert(p.code.end(), block.code.begin(), block.code.end());
        }
    }
    // A stays the call's number from here to the argument rules below.
    for (int nr : HOT_CALLS) p.ifEqual(static_cast<uint32_t>(nr), SECCOMP_RET_ALLOW);

    // MSG_OOB in a receive, before Android 10 (from 10 there is none: not on the list).
    p.load(offsetof(seccomp_data, nr));
    for (const Flagged &call : OOB_CALLS) {
        if (!oldAndroid) break;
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
    if (threads) {
        // Threads start as they come: a widget's, and the framework's own (vendor hooks start them per binder request).
        // clone: bionic's thread, its exact flags
        // and no bits above them (the kernel reads the low word; 32-bit ABIs have no high word).
#if defined(__LP64__)
        p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_clone, 0, 7);  // past the 7 instructions below
        p.load(argHigh(0));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, 0, 1, 0);
        p.ret(noProc);
#else
        p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_clone, 0, 4);  // past the 4 instructions below
#endif
        p.load(argLow(0));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, THREAD_CLONE, 0, 1);
        p.ret(SECCOMP_RET_ALLOW);
        p.ret(noProc);
        p.load(offsetof(seccomp_data, nr));
    } else {
        // A process of one widget's started every thread it needs before the filter (WidgetEngineService): no more.
        // Audit answers too, without a trap: bionic makes the call with every signal blocked, where a trap kills.
        p.ifEqual(__NR_clone, enforce ? unlisted : (SECCOMP_RET_ERRNO | EPERM));
    }

    // openat to read only: never to write (/proc/self/mem would write past the executable-memory rule), create,
    // truncate or append. The font stack opens a font file as a text first needs it, and a font it cannot open ends the
    // process. Before Android 10 also to read and write a file there is: ART names its mappings through ashmem's node
    // (and there it may map executable memory anyway). Which files open at all is the device policy's (an isolated
    // process has no file of its own and none of the app's).
    // From Android 10 the file broker opens it (a path under the fonts' directories, the client's file gate decides),
    // and looks at a file's status by its path.
    const uint32_t brokered = SECCOMP_RET_TRAP | BROKER_DATA;
    p.load(offsetof(seccomp_data, nr));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_openat, 0, 4);
    p.load(argLow(2));
    p.op(BPF_JMP | BPF_JSET | BPF_K, oldAndroid ? OPEN_WRITES & ~static_cast<uint32_t>(O_RDWR) : OPEN_WRITES, 0, 1);
    p.ret(denied);
    p.ret(oldAndroid || !broker::available ? SECCOMP_RET_ALLOW : brokered);
    if (!oldAndroid) {
        p.load(offsetof(seccomp_data, nr));
#if defined(__NR_newfstatat)
        p.ifEqual(__NR_newfstatat, broker::available ? brokered : unlisted);
#else
        p.ifEqual(__NR_fstatat64, broker::available ? brokered : unlisted);
#endif
        p.ifEqual(__NR_statx, broker::available ? brokered : unlisted);
    }

    // tgkill to this process only: abort's end, never a signal to another process. (kill is off the list: the
    // memory watcher ends the process by exit.)
    const uint32_t self = static_cast<uint32_t>(getpid());
    for (int nr : {__NR_tgkill}) {
        p.load(offsetof(seccomp_data, nr));
#if defined(__LP64__)
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, 6);
        p.load(argHigh(0));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, 0, 0, 3);
#else
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, 4);
#endif
        p.load(argLow(0));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, self, 0, 1);
        p.ret(SECCOMP_RET_ALLOW);
        p.ret(denied);
    }

    // prctl: a thread's name and an anonymous mapping's (bionic names its own); no other option.
    p.load(offsetof(seccomp_data, nr));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_prctl, 0, 6);  // past the 6 instructions below
    p.load(argLow(0));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, PR_SET_NAME, 2, 0);
    p.op(BPF_JMP | BPF_JEQ | BPF_K, PR_GET_NAME, 1, 0);
    p.op(BPF_JMP | BPF_JEQ | BPF_K, 0x53564d41 /* PR_SET_VMA */, 0, 1);
    p.ret(SECCOMP_RET_ALLOW);
    p.ret(unlisted);

    // fcntl: a copy of a descriptor the process has (F_DUPFD_CLOEXEC), libbinder's for a descriptor in a reply (the
    // file broker's); no other command.
    for (int nr : FCNTL_CALLS) {
        p.load(offsetof(seccomp_data, nr));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, 4);
        p.load(argLow(1));
        p.op(BPF_JMP | BPF_JEQ | BPF_K, F_DUPFD_CLOEXEC, 0, 1);
        p.ret(SECCOMP_RET_ALLOW);
        p.ret(unlisted);
    }

    // mmap and mprotect from Android 10: memory to read and write, never new executable memory. The engines interpret
    // (Nova: no JIT), ART's JIT writes its code through a second, writable view of the cache it mapped at
    // start, and the libraries are loaded before the filter: code that escapes an engine cannot map or make
    // executable any code of its own. Before 10 ART's JIT turns its cache writable and executable by turns.
    for (int nr : MAP_CALLS) {
        p.load(offsetof(seccomp_data, nr));
        if (oldAndroid) {
            p.ifEqual(static_cast<uint32_t>(nr), SECCOMP_RET_ALLOW);
            continue;
        }
        p.op(BPF_JMP | BPF_JEQ | BPF_K, static_cast<uint32_t>(nr), 0, 4);
        p.load(argLow(2));
        p.op(BPF_JMP | BPF_JSET | BPF_K, PROT_EXEC, 0, 1);
        p.ret(denied);
        p.ret(SECCOMP_RET_ALLOW);
    }

    // madvise: the advice of MADVISE_ADVICE; another gets EINVAL, what a kernel without it answers.
    p.load(offsetof(seccomp_data, nr));
    {
        Program block;
        block.load(argLow(2));
        for (uint32_t advice : MADVISE_ADVICE) block.ifEqual(advice, SECCOMP_RET_ALLOW);
        block.ret(enforce ? (SECCOMP_RET_ERRNO | EINVAL) : trap);
        p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_madvise, 0, static_cast<uint8_t>(block.code.size()));
        p.code.insert(p.code.end(), block.code.begin(), block.code.end());
    }

#ifdef __NR_userfaultfd
    // userfaultfd: ART's concurrent mark-compact GC (Android 14+) uses it, user-mode faults only. Kernel-mode faults
    // are what makes it an exploit primitive (stalling the kernel mid-copy), and UFFD_USER_MODE_ONLY takes them away.
    // A short traced run seldom compacts; a widget left open does.
    p.load(offsetof(seccomp_data, nr));
    p.op(BPF_JMP | BPF_JEQ | BPF_K, __NR_userfaultfd, 0, 4);
    p.load(argLow(0));
    p.op(BPF_JMP | BPF_JSET | BPF_K, 1 /* UFFD_USER_MODE_ONLY */, 0, 1);
    p.ret(SECCOMP_RET_ALLOW);
    p.ret(kill);
#endif

    // Everything else by the list, whatever is not on it refused.
    std::map<uint32_t, Kind> kinds;
    for (const Rule &rule : RULES) {
        auto it = kinds.find(static_cast<uint32_t>(rule.nr));
        if (it == kinds.end()) kinds[static_cast<uint32_t>(rule.nr)] = rule.kind;
        else it->second = std::min(it->second, rule.kind);
    }
    auto actionOf = [&](Kind kind) -> uint32_t {
        switch (kind) {
            case KILL: return kill;
            case NO_PROC: return noProc;
            case DENY: return denied;
            case REFUSE: return unlisted;
            case OLD:
            case LOGS:
            case THREADS:
            case ALLOW: break;
        }
        return allowedHere(kind) ? SECCOMP_RET_ALLOW : unlisted;
    };
    std::vector<Range> ranges;
    auto add = [&](uint32_t start, uint32_t action) {
        if (ranges.empty() || ranges.back().action != action) ranges.push_back({start, action});
    };
    add(0, unlisted);
    for (const auto &[nr, kind] : kinds) {
        if (!ranges.empty() && ranges.back().start == nr) ranges.pop_back();  // a listed number at 0
        add(nr, actionOf(kind));
        if (nr != UINT32_MAX) add(nr + 1, unlisted);
    }
    p.load(offsetof(seccomp_data, nr));
    search(p, ranges, 0, ranges.size());
    return p;
}

}  // namespace

// 0 when the filter is on; else the errno of the step that failed (the service then makes no session).
// The process's own end (the memory watcher's), by exit_group: kill is off the list.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetEngineService_exitNow(JNIEnv *, jclass, jint status) {
    _exit(status);
}

// The client's file gate (WidgetFileGate), handed over right after the bind (IWidgetEngine#files): the broker's way out.
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetEngineService_fileGate(JNIEnv *env, jclass,
        jobject binder) {
    using namespace broker;
    if (!available || !binder || gate.load()) return;
    static AIBinder_Class *clazz = api.defineClass(DESCRIPTOR, [](void *args) { return args; }, [](void *) {}, noTransact);
    AIBinder *remote = api.fromJavaBinder(env, binder);
    if (!remote) return;
    // The binder must be the gate (its descriptor), or no call goes out.
    if (!clazz || !api.associateClass(remote, clazz)) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "the file gate is not WidgetFileGate: no file opens");
        return;
    }
    gate.store(remote);  // kept: the process ends with its client
    gateSet.store(1);
    futex(&gateSet, FUTEX_WAKE_PRIVATE, INT32_MAX);
}

// `threads`: the process may start threads after this (it runs every widget); without it, clone is refused. `log`: a
// private build, whose engine writes to the log. `sdk`: the device's Android version.
extern "C" JNIEXPORT jint JNICALL Java_org_telegram_utils_twidget_WidgetEngineService_installSeccomp(JNIEnv *, jclass,
        jboolean enforce, jboolean log, jboolean threads, jint sdk) {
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
    threadsAllowed = threads;
    oldAndroid = sdk < 29;
    logsAllowed = log;
    // From Android 10 the file broker, its thread started now. Without libbinder_ndk's calls (none seen) openat is
    // allowed to read as before Android 10, and the stat calls by path refused.
    if (!oldAndroid && !broker::start())
        __android_log_print(ANDROID_LOG_ERROR, TAG, "no file broker (libbinder_ndk): files open to read");
    if (!enforce) {
        sem_init(&wake, 0, 0);
        // Before the filter: a process that may not start threads cannot start this one after it.
        pthread_t thread;
        if (pthread_create(&thread, nullptr, reporter, nullptr) == 0) pthread_detach(thread);
    }
    if (!enforce || broker::available) {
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
    // A private build's log, connected now (liblog keeps the socket to logd): the filter has no socket or connect.
    if (log) __android_log_print(ANDROID_LOG_INFO, TAG, "filter: %s", enforce ? "enforce" : "audit");
    // The time zone, read now: bionic keeps it, and no widget code has run yet.
    tzset();
    time_t now = time(nullptr);
    struct tm local = {};
    localtime_r(&now, &local);
    const bool killAvailable = killProcessAvailable();
    Program program = build(enforce, killAvailable, threads);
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
        __android_log_print(ANDROID_LOG_INFO, TAG, "filter on: %s, %zu instructions, %s, %s, %s", enforce ? "enforce" : "audit",
                program.code.size(), threads ? "threads as needed" : "no new threads", broker::available ? "file broker" : "files to read",
                killAvailable ? "kill process" : "trap (no KILL_PROCESS in this kernel)");
    return 0;
}

// A font every Android from 10 has, the self-test's file through the broker.
constexpr const char *FONT_PROBE = "/system/fonts/Roboto-Regular.ttf";

// Debug builds: what the filter answers, a log line each, and a line a group that says whether it is as it should be.
// `paths`: the app's own places (its data directory, its directory on the shared storage) and the shared storage,
// none of which an isolated process may open. Audit: each refused call also shows up as an "audit:" line, then gets
// the kernel's own answer (exec and thread start still EPERM).
extern "C" JNIEXPORT void JNICALL Java_org_telegram_utils_twidget_WidgetEngineService_seccompSelfTest(JNIEnv *env, jclass,
        jobjectArray paths) {
    auto run = [](const char *what, long result) {
        int error = result < 0 ? errno : 0;
        __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: %s -> %ld (%s)", what, result, error ? strerror(error) : "ok");
        return error;
    };
    auto verdict = [](bool ok, const char *good, const char *bad) {
        __android_log_print(ok || !enforcing ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR, TAG, "self-test: %s", ok ? good : bad);
    };
    run("execve(NULL)", syscall(__NR_execve, nullptr, nullptr, nullptr));
    {
        // Calls off the list, harmless ones the system's filter allows: ENOSYS enforcing, and the process goes on.
        bool refused = true;
        refused &= run("capset(NULL)", syscall(__NR_capset, nullptr, nullptr)) == ENOSYS;
        refused &= run("personality(query)", syscall(__NR_personality, 0xffffffffL)) == ENOSYS;
        utsname name = {};
        refused &= run("uname", syscall(__NR_uname, &name)) == ENOSYS;
        int pipes[2] = {-1, -1};
        long piped = syscall(__NR_pipe2, pipes, O_CLOEXEC);
        refused &= run("pipe2", piped) == ENOSYS;
        if (piped == 0) close(pipes[0]), close(pipes[1]);
#if defined(__NR_socket)
        long fd = syscall(__NR_socket, AF_UNIX, SOCK_DGRAM | SOCK_CLOEXEC, 0);
        refused &= run("socket(AF_UNIX)", fd) == ENOSYS;
        if (fd >= 0) close(static_cast<int>(fd));
#endif
        verdict(refused, "calls off the list refused (ENOSYS), process alive", "calls off the list NOT refused");
    }
    {
        // Calls on the list, made directly (not through the vDSO or a cache in libc): each must work.
        char failed[512] = "";
        int works = 0;
        auto expect = [&](const char *what, bool ok) {
            if (ok) works++;
            else strlcat(failed, what, sizeof(failed)), strlcat(failed, " ", sizeof(failed));
        };
        expect("getpid", syscall(__NR_getpid) == getpid());
        expect("gettid", syscall(__NR_gettid) > 0);
        expect("getuid", syscall(__NR_getuid) >= 0);
        timespec now = {};
        expect("clock_gettime", syscall(__NR_clock_gettime, CLOCK_MONOTONIC, &now) == 0);
#ifdef __NR_clock_gettime64
        // The 32-bit ABIs' 64-bit time, into the kernel's 16-byte timespec (theirs is 8 bytes). It is Linux 5.1: an
        // older kernel answers ENOSYS itself.
        struct {
            int64_t sec, nsec;
        } now64 = {};
        long gotTime = syscall(__NR_clock_gettime64, CLOCK_MONOTONIC, &now64);
        if (gotTime < 0 && errno == ENOSYS) works++;
        else expect("clock_gettime64", gotTime == 0);
#endif
        timespec zero = {};
        expect("nanosleep", syscall(__NR_nanosleep, &zero, nullptr) == 0);
        uint8_t random[16];
        // getrandom is Linux 3.17: an older kernel (some Android 6-8 devices) answers ENOSYS itself, and the libraries
        // read /dev/urandom there.
        long got = syscall(__NR_getrandom, random, sizeof(random), 0);
        if (got < 0 && errno == ENOSYS && oldAndroid) works++;
        else expect("getrandom", got == static_cast<long>(sizeof(random)));
        expect("brk", syscall(__NR_brk, 0) != -1);
        {
            // Before Android 10 a file opens to read; from 10 a font, through the file broker, and its status by its path.
            const char *path = oldAndroid ? "/proc/self/stat" : FONT_PROBE;
            int file = static_cast<int>(syscall(__NR_openat, AT_FDCWD, path, O_RDONLY | O_CLOEXEC, 0));
            expect("openat", file >= 0);
            if (file >= 0) {
                char buffer[64];
                expect("read", syscall(__NR_read, file, buffer, sizeof(buffer)) > 0);
                expect("lseek", lseek(file, 0, SEEK_SET) == 0);
                struct stat st = {};
                expect("fstat", fstat(file, &st) == 0);
                if (!oldAndroid) {
                    struct stat byPath = {};
                    expect("fstatat", fstatat(AT_FDCWD, path, &byPath, 0) == 0 && byPath.st_ino == st.st_ino);
                    struct statx sx = {};
                    expect("statx", syscall(__NR_statx, AT_FDCWD, path, 0, STATX_BASIC_STATS, &sx) == 0 && sx.stx_ino == st.st_ino);
                    // A descriptor's status by an empty path: answered in the handler, not by the broker.
                    sx = {};
                    expect("statx(AT_EMPTY_PATH)", syscall(__NR_statx, file, "", AT_EMPTY_PATH, STATX_BASIC_STATS, &sx) == 0
                            && sx.stx_size == static_cast<uint64_t>(st.st_size) && sx.stx_ino == st.st_ino);
                    struct stat byDescriptor = {};
                    expect("fstatat(AT_EMPTY_PATH)", fstatat(file, "", &byDescriptor, AT_EMPTY_PATH) == 0
                            && byDescriptor.st_ino == st.st_ino && byDescriptor.st_size == st.st_size);
                }
                expect("close", syscall(__NR_close, file) == 0);
            }
        }
        void *map = mmap(nullptr, 4096, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
        expect("mmap", map != MAP_FAILED);
        if (map != MAP_FAILED) {
            expect("mprotect", mprotect(map, 4096, PROT_READ) == 0);
            expect("madvise", madvise(map, 4096, MADV_DONTNEED) == 0);
            expect("munmap", munmap(map, 4096) == 0);
        }
        expect("sched_yield", syscall(__NR_sched_yield) == 0);
        int word = 0;
        expect("futex(FUTEX_WAKE_PRIVATE)", syscall(__NR_futex, &word, FUTEX_WAKE_PRIVATE, 1, nullptr, nullptr, 0) == 0);
        expect("tgkill(self, 0)", syscall(__NR_tgkill, getpid(), gettid(), 0) == 0);
        char thread[16] = {};
        expect("prctl(PR_GET_NAME)", syscall(__NR_prctl, PR_GET_NAME, thread, 0, 0, 0) == 0);
        __android_log_print(failed[0] ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, TAG, "self-test: %d calls on the list work%s%s",
                works, failed[0] ? ", FAILED: " : "", failed);
    }
    {
        // The rules on arguments: nothing opened to write, no executable memory, no signal to another process, and in
        // a process of one widget's no new thread.
        bool held = true;
        long fd = syscall(__NR_openat, AT_FDCWD, "/data/local/tmp/twidget-probe", O_WRONLY | O_CREAT | O_CLOEXEC, 0600);
        held &= run("openat(O_WRONLY | O_CREAT)", fd) == EPERM;
        if (fd >= 0) close(static_cast<int>(fd));
        if (!oldAndroid) {
            fd = syscall(__NR_openat, AT_FDCWD, "/proc/self/mem", O_RDWR | O_CLOEXEC, 0);
            held &= run("openat(/proc/self/mem, O_RDWR)", fd) == EPERM;
            if (fd >= 0) close(static_cast<int>(fd));
            // The file gate's paths: a file outside the fonts' directories, one through `..`, one relative.
            for (const char *path : {"/proc/self/stat", "/system/fonts/../build.prop", "proc/self/stat"}) {
                fd = syscall(__NR_openat, AT_FDCWD, path, O_RDONLY | O_CLOEXEC, 0);
                char what[96];
                snprintf(what, sizeof(what), "openat(%s)", path);
                held &= run(what, fd) == EACCES;
                if (fd >= 0) close(static_cast<int>(fd));
            }
            struct stat st = {};
            held &= run("fstatat(/system/build.prop)", fstatat(AT_FDCWD, "/system/build.prop", &st, 0)) == EACCES;
        }
        if (!oldAndroid) {
            void *code = mmap(nullptr, 4096, PROT_READ | PROT_EXEC, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
            held &= run("mmap(PROT_EXEC)", code == MAP_FAILED ? -1 : 0) == EPERM;
            if (code != MAP_FAILED) munmap(code, 4096);
            void *data = mmap(nullptr, 4096, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
            if (data != MAP_FAILED) {
                held &= run("mprotect(PROT_EXEC)", mprotect(data, 4096, PROT_READ | PROT_EXEC)) == EPERM;
                munmap(data, 4096);
            }
        }
        int word = 0;
        if (!oldAndroid)
            held &= run("futex(FUTEX_WAKE), shared", syscall(__NR_futex, &word, FUTEX_WAKE, 1, nullptr, nullptr, 0)) == ENOSYS;
        held &= run("futex(FUTEX_UNLOCK_PI_PRIVATE)", syscall(__NR_futex, &word, FUTEX_UNLOCK_PI_PRIVATE, 0, nullptr,
                nullptr, 0)) == ENOSYS;
        void *page = mmap(nullptr, 4096, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
        if (page != MAP_FAILED) {
            held &= run("madvise(MADV_DOFORK)", madvise(page, 4096, MADV_DOFORK)) == EINVAL;
            munmap(page, 4096);
        }
        held &= run("tgkill(1, 1, 0)", syscall(__NR_tgkill, 1, 1, 0)) == EPERM;
        held &= run("prctl(PR_GET_DUMPABLE)", syscall(__NR_prctl, PR_GET_DUMPABLE, 0, 0, 0, 0)) == ENOSYS;
        pthread_t thread;
        int started = pthread_create(&thread, nullptr, [](void *) -> void * { return nullptr; }, nullptr);
        if (started == 0) pthread_join(thread, nullptr);
        __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: pthread_create -> %s", started ? strerror(started) : "a thread");
        held &= threadsAllowed ? started == 0 : started != 0;
        verdict(held, "rules on arguments hold", "rules on arguments do NOT hold");
    }
    {
        // The app's files: none opens to read either. From Android 10 the file gate refuses them; before, that is the
        // isolated process (its own uid, SELinux's isolated_app), as the filter cannot see paths.
        bool closed = true;
        jsize count = paths ? env->GetArrayLength(paths) : 0;
        for (jsize i = 0; i < count; i++) {
            auto path = static_cast<jstring>(env->GetObjectArrayElement(paths, i));
            if (!path) continue;
            const char *chars = env->GetStringUTFChars(path, nullptr);
            int fd = open(chars, O_RDONLY | O_DIRECTORY | O_CLOEXEC);
            int error = fd < 0 ? errno : 0;
            if (fd >= 0) close(fd), closed = false;
            __android_log_print(ANDROID_LOG_INFO, TAG, "self-test: open(%s) -> %s", chars, fd >= 0 ? "OPENS" : strerror(error));
            env->ReleaseStringUTFChars(path, chars);
            env->DeleteLocalRef(path);
        }
        verdict(closed, "none of the app's places opens", "one of the app's places OPENS");
    }
    {
        // A command that is not on the list, on a file that would answer it (its size: 0 for one of procfs).
        int fd = open(oldAndroid ? "/proc/self/stat" : FONT_PROBE, O_RDONLY | O_CLOEXEC);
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
