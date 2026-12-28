//! Installer payload is separate from the launcher so each Authenticode signature survives extraction.
use std::io::{self, Read, Seek, SeekFrom};
pub const MARKER: &[u8; 13] = b"Lume.Setup.v2";
pub fn range(file: &mut std::fs::File) -> io::Result<Option<(u64, u64)>> {
    let size = file.metadata()?.len();
    let mut end = size;
    let mut dos = [0; 64];
    file.rewind()?;
    if file.read_exact(&mut dos).is_ok() && &dos[..2] == b"MZ" {
        let pe = u32::from_le_bytes(dos[60..64].try_into().unwrap()) as u64;
        if pe <= 1024 * 1024 && pe + 152 < size {
            file.seek(SeekFrom::Start(pe))?;
            let mut header = [0; 26];
            file.read_exact(&mut header)?;
            if &header[..4] == b"PE\0\0" {
                let directory = match u16::from_le_bytes([header[24], header[25]]) {
                    0x20b => Some(112),
                    0x10b => Some(96),
                    _ => None,
                };
                if let Some(directory) = directory {
                    file.seek(SeekFrom::Start(pe + 24 + directory + 32))?;
                    let mut entry = [0; 8];
                    file.read_exact(&mut entry)?;
                    let offset = u32::from_le_bytes(entry[..4].try_into().unwrap()) as u64;
                    let length = u32::from_le_bytes(entry[4..].try_into().unwrap()) as u64;
                    if offset > 0 && length > 0 && offset + length == size {
                        end = offset;
                    }
                }
            }
        }
    }
    for padding in 0..8 {
        if end < 21 + padding {
            continue;
        }
        file.seek(SeekFrom::Start(end - 21 - padding))?;
        let mut footer = [0; 21];
        file.read_exact(&mut footer)?;
        if &footer[8..] == MARKER {
            let length = u64::from_le_bytes(footer[..8].try_into().unwrap());
            if length == 0 || length > end - 21 - padding {
                return Err(io::Error::other("Invalid Lume installer payload"));
            }
            return Ok(Some((end - 21 - padding - length, length)));
        }
    }
    // Compatibility with previously distributed unsigned installers.
    if size >= 13 {
        file.seek(SeekFrom::End(-13))?;
        let mut tail = [0; 13];
        file.read_exact(&mut tail)?;
        if &tail == b"Lume.Setup.v1" {
            return Ok(Some((0, size - 13)));
        }
    }
    Ok(None)
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn extracts_signed_payload_without_copying_the_launcher_or_certificate() {
        let path = std::env::temp_dir().join(format!("lume-payload-{}", uuid::Uuid::new_v4()));
        let payload = b"signed portable fixture";
        let mut bytes = vec![0u8; 512];
        bytes[..2].copy_from_slice(b"MZ");
        bytes[60..64].copy_from_slice(&64u32.to_le_bytes());
        bytes[64..68].copy_from_slice(b"PE\0\0");
        bytes[88..90].copy_from_slice(&0x20bu16.to_le_bytes());
        bytes.extend(payload);
        bytes.extend((payload.len() as u64).to_le_bytes());
        bytes.extend(MARKER);
        while bytes.len() % 8 != 0 {
            bytes.push(0);
        }
        let cert = bytes.len() as u32;
        bytes[232..236].copy_from_slice(&cert.to_le_bytes());
        bytes[236..240].copy_from_slice(&32u32.to_le_bytes());
        bytes.extend([0; 32]);
        std::fs::write(&path, bytes).unwrap();
        let mut f = std::fs::File::open(&path).unwrap();
        assert_eq!(range(&mut f).unwrap(), Some((512, payload.len() as u64)));
        drop(f);
        std::fs::remove_file(path).unwrap();
    }
}
