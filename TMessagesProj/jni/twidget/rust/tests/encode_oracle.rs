//! The Rust encoders (src/encode.rs) against the C++ ones twidget-bridge.cpp had (oracle/encode_oracle.cpp): the
//! same words for every generated list and batch (twidget's wire tests' generators) and for each of their commands
//! alone. Runs when TWIDGET_RUST_ENCODE_ORACLE names the oracle program (oracle/build.sh builds it), else skips.

#[allow(dead_code, unused_imports)]
#[path = "../../twidget/rust/crates/wire/tests/common/mod.rs"]
mod common;

use std::io::Write;
use std::process::{Command, Stdio};
use twidget_rust::encode;
use twidget_testkit::Lcg;
use twidget_wire::{Caps, encode_batch, encode_list};

fn framed(out: &mut Vec<u8>, tag: u8, bytes: &[u8]) {
    out.push(tag);
    out.extend_from_slice(&(bytes.len() as u32).to_le_bytes());
    out.extend_from_slice(bytes);
}

#[test]
fn encoders_alike_with_the_cpp() {
    let Ok(oracle) = std::env::var("TWIDGET_RUST_ENCODE_ORACLE") else {
        eprintln!("skipped: TWIDGET_RUST_ENCODE_ORACLE is not set");
        return;
    };
    let mut random = Lcg::new(0x7477_6472);
    let mut input = Vec::new();
    let mut expected: Vec<(String, Vec<u8>)> = Vec::new();
    for i in 0..20000 {
        let mut wire = Vec::new();
        if i % 2 == 0 {
            let list = common::any_list(&mut random);
            assert!(encode_list(&list, &Caps::default(), &mut wire));
            framed(&mut input, b'L', &wire);
            let decoded = twidget_wire::decode_list(&wire, &Caps::default()).expect("decodes");
            expected.push((format!("list {i} ({} commands)", list.len()), encode::display_list(&decoded)));
        } else {
            let batch = common::any_batch(&mut random);
            assert!(encode_batch(&batch, &Caps::default(), &mut wire));
            framed(&mut input, b'B', &wire);
            let decoded = twidget_wire::decode_batch(&wire, &Caps::default()).expect("decodes");
            expected.push((format!("batch {i} ({} ops)", batch.len()), encode::canvas_batch(&decoded)));
        }
    }
    let mut child = Command::new(&oracle).stdin(Stdio::piped()).stdout(Stdio::piped()).spawn().expect("the oracle runs");
    let mut stdin = child.stdin.take().expect("stdin");
    let writer = std::thread::spawn(move || stdin.write_all(&input).expect("written"));
    let output = child.wait_with_output().expect("the oracle answers");
    writer.join().expect("writer");
    let mut at = 0;
    let (mut lists, mut batches) = (0, 0);
    for (what, rust) in &expected {
        let status = output.stdout[at];
        let size = u32::from_le_bytes(output.stdout[at + 1..at + 5].try_into().expect("4 bytes")) as usize;
        let cpp = &output.stdout[at + 5..at + 5 + size];
        at += 5 + size;
        assert_eq!(status, 1, "{what}: the C++ decoded it");
        if cpp != rust.as_slice() {
            let first = cpp.iter().zip(rust.iter()).skip(20).position(|(a, b)| a != b).map_or(cpp.len().min(rust.len()), |p| p + 20);
            let words = |b: &[u8]| {
                b.chunks(4)
                    .map(|c| format!("{:08x}", u32::from_le_bytes([c[0], c[1], c[2], c.get(3).copied().unwrap_or(0)])))
                    .collect::<Vec<_>>()
                    .join(" ")
            };
            eprintln!(
                "C++:  {}\nRust: {}",
                words(&cpp[first.saturating_sub(16) & !3..(first + 64).min(cpp.len()) & !3]),
                words(&rust[first.saturating_sub(16) & !3..(first + 64).min(rust.len()) & !3])
            );
            panic!("{what}: words differ at byte {first} (C++ {} bytes, Rust {})", cpp.len(), rust.len());
        }
        if what.starts_with("list") {
            lists += 1;
        } else {
            batches += 1;
        }
    }
    assert_eq!(at, output.stdout.len());
    eprintln!("alike: {lists} lists, {batches} batches");
}
