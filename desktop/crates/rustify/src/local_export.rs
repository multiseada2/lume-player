//! Export tracks resolved by the local library registry.
use super::*;
use std::fs::OpenOptions;
use std::io;
use std::path::Path;

#[derive(Clone, Copy)]
pub enum Quality {
    Original,
    Wav16,
    Wav24,
}

impl Quality {
    pub const ALL: [Self; 3] = [Self::Original, Self::Wav16, Self::Wav24];

    pub fn label(self) -> &'static str {
        match self {
            Self::Original => tr("Save original file"),
            Self::Wav16 => tr("Save WAV · 16-bit"),
            Self::Wav24 => tr("Save WAV · 24-bit"),
        }
    }
}

impl Desk {
    pub fn save_local_audio(&self, ctx: &mut Context, uri: String, quality: Quality) {
        let jobs = self.jobs.clone();
        let directory = self.download_dir();
        tokio::task::spawn_blocking(move || {
            let result = local_files::path_for_uri(&uri)
                .ok_or_else(|| "Local file unavailable".to_owned())
                .and_then(|path| save(&path, &directory, quality));
            jobs.send(worker::Event::LocalAudioSaved(result));
        });
        ctx.toast(Some(Icon::Download), tr("Saving local audio…"));
    }
}

fn save(source: &Path, directory: &Path, quality: Quality) -> Result<String, String> {
    let convert = |error: io::Error| error.to_string();
    let stem = source
        .file_stem()
        .and_then(|s| s.to_str())
        .ok_or("Invalid filename")?;
    let extension = match quality {
        Quality::Original => source
            .extension()
            .and_then(|s| s.to_str())
            .ok_or("Missing file extension")?,
        _ => "wav",
    };
    std::fs::create_dir_all(directory).map_err(convert)?;
    for index in 1..=1000 {
        let name = if index == 1 {
            format!("{stem}.{extension}")
        } else {
            format!("{stem} ({index}).{extension}")
        };
        let output = directory.join(&name);
        let mut file = match OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(&output)
        {
            Ok(file) => file,
            Err(error) if error.kind() == io::ErrorKind::AlreadyExists => continue,
            Err(error) => return Err(convert(error)),
        };
        let result = match quality {
            Quality::Original => std::fs::File::open(source)
                .and_then(|mut input| {
                    io::copy(&mut input, &mut file)?;
                    file.sync_all()
                })
                .map_err(convert),
            Quality::Wav16 => rustify_player::write_local_wav(source, &mut file, 16),
            Quality::Wav24 => rustify_player::write_local_wav(source, &mut file, 24),
        };
        drop(file);
        if result.is_err() {
            let _ = std::fs::remove_file(output);
        }
        return result.map(|_| name);
    }
    Err("No available filename in the downloads folder".to_owned())
}
