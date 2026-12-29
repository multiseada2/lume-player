//! WAV export for local files supplied by the listener.
use crate::StreamDecoder;
use std::io::{BufWriter, Seek, SeekFrom, Write};
use std::path::Path;

pub fn write_local_wav(source: &Path, output: &mut std::fs::File, bits: u16) -> Result<(), String> {
    if !matches!(bits, 16 | 24) {
        return Err("Unsupported WAV sample format".into());
    }
    let mut source = StreamDecoder::file(source)?;
    let stride = usize::from(bits / 8);
    let channels = u16::try_from(source.channels).map_err(|e| e.to_string())?;
    let block = channels
        .checked_mul(bits / 8)
        .ok_or("Invalid channel count")?;
    let bytes_per_second = source
        .rate
        .checked_mul(u32::from(block))
        .ok_or("Invalid sample rate")?;
    let mut writer = BufWriter::new(output);
    let mut header = Vec::with_capacity(44);
    header.extend(b"RIFF\0\0\0\0WAVEfmt ");
    header.extend(16u32.to_le_bytes());
    header.extend(1u16.to_le_bytes());
    header.extend(channels.to_le_bytes());
    header.extend(source.rate.to_le_bytes());
    header.extend(bytes_per_second.to_le_bytes());
    header.extend(block.to_le_bytes());
    header.extend(bits.to_le_bytes());
    header.extend(b"data\0\0\0\0");
    let io = |error: std::io::Error| error.to_string();
    writer.write_all(&header).map_err(io)?;
    let mut total = 0u32;
    let mut encoded = Vec::new();
    let scale = (1u32 << (bits - 1)) as f32;
    loop {
        let samples = source.samples();
        let size = samples
            .len()
            .checked_mul(stride)
            .and_then(|bytes| u32::try_from(bytes).ok())
            .ok_or("WAV is too large")?;
        total = total
            .checked_add(size)
            .filter(|size| *size <= u32::MAX - 37)
            .ok_or("WAV is too large")?;
        encoded.clear();
        encoded.reserve(size as usize);
        for value in samples {
            let sample = (value.clamp(-1., 1.) * scale)
                .round()
                .clamp(-scale, scale - 1.) as i32;
            encoded.extend_from_slice(&sample.to_le_bytes()[..stride]);
        }
        writer.write_all(&encoded).map_err(io)?;
        if !source.advance()? {
            break;
        }
    }
    let padding = total % 2;
    if padding == 1 {
        writer.write_all(&[0]).map_err(io)?;
    }
    writer.seek(SeekFrom::Start(4)).map_err(io)?;
    writer
        .write_all(&(total + 36 + padding).to_le_bytes())
        .map_err(io)?;
    writer.seek(SeekFrom::Start(40)).map_err(io)?;
    writer.write_all(&total.to_le_bytes()).map_err(io)?;
    writer.flush().map_err(io)?;
    writer.get_ref().sync_all().map_err(io)
}

#[test]
fn converts_owned_pcm_to_24_bit_without_changing_rate_or_samples() {
    use std::fs::{self, File};
    let folder = std::env::temp_dir().join(format!(
        "lume-export-{}-{:?}",
        std::process::id(),
        std::thread::current().id()
    ));
    fs::create_dir_all(&folder).unwrap();
    let input = folder.join("input.wav");
    let output = folder.join("output.wav");
    let mut bytes = Vec::new();
    bytes.extend(b"RIFF");
    bytes.extend(42u32.to_le_bytes());
    bytes.extend(b"WAVEfmt ");
    bytes.extend(16u32.to_le_bytes());
    bytes.extend(1u16.to_le_bytes());
    bytes.extend(1u16.to_le_bytes());
    bytes.extend(48000u32.to_le_bytes());
    bytes.extend(96000u32.to_le_bytes());
    bytes.extend(2u16.to_le_bytes());
    bytes.extend(16u16.to_le_bytes());
    bytes.extend(b"data");
    bytes.extend(6u32.to_le_bytes());
    for sample in [0i16, 16384, -16384] {
        bytes.extend(sample.to_le_bytes());
    }
    fs::write(&input, bytes).unwrap();
    write_local_wav(&input, &mut File::create(&output).unwrap(), 24).unwrap();
    let decoded = StreamDecoder::file(&output).unwrap();
    assert_eq!(decoded.rate, 48000);
    assert_eq!(decoded.channels, 1);
    assert_eq!(decoded.samples(), &[0., 0.5, -0.5]);
    assert_eq!(fs::metadata(&output).unwrap().len(), 54);
    drop(decoded);
    fs::remove_dir_all(folder).unwrap();
}
