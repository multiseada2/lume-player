<div align="center">
<img src="android/app/src/main/res/drawable-nodpi/lume_crystal.png" width="112" alt="Lume">

# Lume Player

Player de música para Android com cores da capa, Spectrum, letras, fila e efeitos de áudio.

**[Baixar o APK para ARM64](https://github.com/multiseada2/lume-player/releases/download/v4.0.0-square05/Lume-4.0.0-square05-arm64.apk)** · [Notas da versão](https://github.com/multiseada2/lume-player/releases/tag/v4.0.0-square05) · [Código Android](android/)

Android 8+ · 4.0.0-square05 · Versão oficial do projeto
</div>

## Dentro do Lume

<p align="center">
<img width="31%" src="docs/lume/square04-retorno.png" alt="YouTube Music com o mini player restaurado">
<img width="31%" src="docs/lume/square05-fila.png" alt="Fila do YouTube Music após dois avanços seguidos">
<img width="31%" src="docs/lume/square04-spotify.png" alt="Spotify sem a fila do YouTube Music">
</p>

O player acompanha as cores do álbum. Toque na faixa do mini player para abrir a capa ou use a barra inferior para acompanhar a letra, organizar a fila e ajustar os efeitos. A captura da fila é da square05 e as demais são da square04.

Cada serviço guarda sua fila e posição. Quando você volta ao YouTube Music, pode retomar a faixa de onde parou. O Media3 também pode carregar o início da próxima música em memória, conforme os recursos disponíveis.

Na square05, o player reaproveita os dados da fila e simplifica a transição entre a capa e os painéis. No Spotify, o player web verifica se pode avançar pela fila já carregada.

### Desempenho e vidro

Em celulares básicos, escolha **Desempenho** nas configurações de vidro. Esse perfil usa transparência e reflexos sem capturar a tela atrás dos controles do player. **Equilibrado** e **Qualidade** mantêm o desfoque nos aparelhos compatíveis. O Lume solicita até 120 Hz quando o sistema permite. A taxa real depende do aparelho.

### Instalação e compatibilidade

O APK distribuído pelo projeto usa a chave Android Debug da edição anterior e atualiza o pacote `com.joao.lume.square` com a mesma assinatura. Ele pode conviver com a edição original. O YouTube Music foi testado sem login. A disponibilidade de letras, capas animadas, Spectrum e efeitos varia conforme a faixa e a fonte. O fluxo do Spotify com conta Premium ainda precisa de validação. Integrações não oficiais podem sofrer interrupções ou restrições de conta.

### Desenvolvimento

Abra **[android/](android/)** no Android Studio para compilar a edição atual. A pasta app na raiz conserva o projeto original. Consulte [LUME.md](android/LUME.md) para os pré-requisitos e [as notas desta versão](docs/lume/RELEASE.md) para os resultados dos testes.

```powershell
Set-Location android
.\gradlew.bat :app:assembleDev :app:testDevUnitTest
```

A edição atual é uma adaptação do [Square 2.13.1](https://github.com/Lelonio/Square/tree/v2.13.1) de Lelonio. Consulte a [licença GPL v3](android/LICENSE) e os [créditos dos componentes](android/README.md).
