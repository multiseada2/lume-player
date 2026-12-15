<div align="center">
<img src="android/app/src/main/res/drawable-nodpi/lume_crystal.png" width="112" alt="Lume">

# Lume Player

Player de música para Android com cores da capa, Spectrum, letras, fila e efeitos de áudio.

**[Baixar o APK para ARM64](https://github.com/multiseada2/lume-player/releases/download/v4.0.0-square03/Lume-4.0.0-square03-arm64.apk)** · [Notas da versão](https://github.com/multiseada2/lume-player/releases/tag/v4.0.0-square03) · [Código Android](android/)

Android 8+ · 4.0.0-square03 · Versão de teste
</div>

## Dentro do Lume

<p align="center">
<img width="24%" src="docs/lume/square03-inicio.png" alt="Início com mini player">
<img width="24%" src="docs/lume/square03-player.png" alt="Gostava Tanto de Você com Spectrum e paleta da capa">
<img width="24%" src="docs/lume/square03-fila.png" alt="Fila de reprodução">
<img width="24%" src="docs/lume/square03-efeitos.png" alt="Velocidade, tom, reverb e temporizador">
</p>

O player acompanha as cores do álbum. Toque na faixa do mini player para abrir a capa ou use a barra inferior para acompanhar a letra, organizar a fila e ajustar os efeitos. As capturas acima são da edição Android em execução.

### Desempenho e vidro

Em celulares básicos, escolha **Desempenho** nas configurações de vidro. Esse perfil usa transparência e reflexos sem capturar a tela atrás dos controles do player. **Equilibrado** e **Qualidade** mantêm o desfoque nos aparelhos compatíveis. O Lume solicita até 120 Hz quando o sistema permite. A taxa real depende do aparelho.

### Instalação e compatibilidade

O APK de teste atualiza o pacote `com.joao.lume.square` com a mesma assinatura. Ele pode conviver com a edição original. O YouTube Music foi testado sem login. A disponibilidade de letras, capas animadas, Spectrum e efeitos varia conforme a faixa e a fonte. O fluxo do Spotify com conta Premium ainda precisa de validação. Integrações não oficiais podem sofrer interrupções ou restrições de conta.

### Desenvolvimento

Abra **[android/](android/)** no Android Studio para compilar a edição atual. A pasta app na raiz conserva o projeto original. Consulte [LUME.md](android/LUME.md) para os pré-requisitos e [as notas desta versão](docs/lume/RELEASE.md) para os resultados dos testes.

```powershell
Set-Location android
.\gradlew.bat :app:assembleDev :app:testDevUnitTest
```

A edição atual é uma adaptação do [Square 2.13.1](https://github.com/Lelonio/Square/tree/v2.13.1) de Lelonio. Consulte a [licença GPL v3](android/LICENSE) e os [créditos dos componentes](android/README.md).
