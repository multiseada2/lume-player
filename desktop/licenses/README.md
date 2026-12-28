# Componentes de áudio

O Lume usa SoundTouch 2.3.2, SoundTouch Rust 0.5.4 e soundtouch-ffi 0.4.1, distribuídos sob LGPL 2.1. Consulte os textos nesta pasta. O restante do projeto mantém suas respectivas licenças.

Os fontes exatos e os checksums estão no Cargo.lock e nos pacotes públicos crates.io. Para reconstruir ou relincar com uma versão modificada do SoundTouch, obtenha o fonte do Lume correspondente ao executável, execute cargo vendor na pasta desktop, configure a fonte vendorizada segundo a saída desse comando, modifique vendor/soundtouch-ffi/soundtouch-2_3_2 e execute cargo build --release --locked -p rustify com Rust estável, compilador C++ e libclang. Os fontes C++ e o wrapper são compilados pelo build.rs do pacote. Não há restrição ao uso de versões modificadas para fins permitidos pela LGPL.

Fontes dos componentes

- https://crates.io/crates/soundtouch/0.5.4
- https://crates.io/crates/soundtouch-ffi/0.4.1
- https://www.surina.net/soundtouch/

Inclua esta pasta e o código-fonte correspondente em distribuições do Lume com esses componentes.
