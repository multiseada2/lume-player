<div align="center">
<img src="android/app/src/main/res/drawable-nodpi/lume_crystal.png" width="112" alt="Lume">

# Lume Player

Player de música para **Windows e Android** com cores da capa, letras, filas e efeitos de áudio.

**[Baixar para Windows x64 · Português (Brasil)](https://github.com/multiseada2/lume-player/releases/tag/v6.1.0-pc.1)** · **[Baixar o APK para Android ARM64](https://github.com/multiseada2/lume-player/releases/download/v5.0.0/Lume-5.0.0-arm64.apk)** · [Todas as versões](https://github.com/multiseada2/lume-player/releases)

Windows 10/11 x64 · Android 8+ ARM64
</div>

## Lume Desktop para Windows

O **LUME 6.1** reúne Spotify e YouTube Music no Windows, com instalador e versão portátil. Alterne entre os serviços nos temas **Liquid Glass** e **Spotify**. Cada serviço guarda sua fila, a faixa atual e a posição de reprodução.

| Troca entre Spotify e YouTube Music | Fundo da capa e painel de letras |
| --- | --- |
| ![O Lume alterna do Spotify para o YouTube Music](docs/lume/pc-troca-servicos.gif) | ![O Lume troca de faixa, muda a cor do fundo e acompanha a letra](docs/lume/pc-fundo-letras.gif) |

As demonstrações foram gravadas com dados simulados na versão de desenvolvimento para PC.

- O fundo acompanha as cores da capa. Escolha entre 11 opções de fundo, incluindo Seda, Marés e Floração.
- Busque dentro de álbuns e playlists, acompanhe as letras disponíveis e abra clipes reconhecidos no YouTube.
- Compartilhe a reprodução no Discord com capa, ícone do serviço e progresso. Ative o compartilhamento em Configurações.

- Login Google em janela do aplicativo, seleção de canais e sincronização de playlists disponíveis na conta.
- Pesquisa de vídeos do YouTube em janela própria do Lume e opção de sincronizar clipes identificados pelo catálogo.
- Transição entre faixas configurável, playlists locais e suporte a imagens GIF e WebP animadas fornecidas pelo serviço.
- Atualizações verificadas em segundo plano ao abrir e a cada seis horas, com confirmação antes de atualizar. Consulte também **Configurações → Verificar atualizações**.

[Guia do desktop e configuração do Discord](desktop/LUME-DESKTOP.md) · [Notas do LUME 6.1](docs/lume/RELEASE-v6.1.0-pc.1.md)

## Lume para Android

[Notas da versão Android 5.0.0](https://github.com/multiseada2/lume-player/releases/tag/v5.0.0) · [Código Android](android/)

### Dentro do Lume

<p align="center">
<img width="31%" src="docs/lume/lume5-player.png" alt="Player do Lume 5 com as cores da capa">
<img width="31%" src="docs/lume/lume5-queue.png" alt="Fila do YouTube Music após dois avanços seguidos">
<img width="31%" src="docs/lume/lume5-home.png" alt="Início com a sessão recuperada no YouTube Music">
</p>

O player acompanha as cores do álbum. Toque na faixa do mini player para abrir a capa ou use a barra inferior para acompanhar a letra, organizar a fila e ajustar os efeitos. As capturas mostram o Lume 5.0 em emulador.

Cada serviço guarda sua fila e posição. Quando você volta ao YouTube Music, pode retomar a faixa de onde parou. O Media3 também pode carregar o início da próxima música em memória, conforme os recursos disponíveis.

A versão 5.0 mantém a faixa atual ao salvar filas longas e impede que respostas antigas substituam a letra da música em reprodução. Quando o SDK do Spotify rejeita um avanço, o Lume pode tentar a fila novamente sem aguardar o temporizador.

### Desempenho e vidro

Em celulares básicos, escolha **Desempenho** nas configurações de vidro. Esse perfil usa transparência e reflexos sem capturar a tela atrás dos controles do player. **Equilibrado** e **Qualidade** mantêm o desfoque nos aparelhos compatíveis. O Lume solicita até 120 Hz quando o sistema permite. A taxa real depende do aparelho.

### Instalação e compatibilidade

O APK distribuído pelo projeto usa a chave Android Debug da edição anterior e atualiza o pacote `com.joao.lume.square` com a mesma assinatura. Ele pode conviver com a edição original. O YouTube Music foi testado sem login. A disponibilidade de letras, capas animadas, Spectrum e efeitos varia conforme a faixa e a fonte. O fluxo do Spotify com conta Premium ainda precisa de validação. Integrações não oficiais podem sofrer interrupções ou restrições de conta.

### Desenvolvimento

Abra **[android/](android/)** no Android Studio para compilar a edição atual. A pasta app na raiz conserva o projeto original. Consulte [LUME.md](android/LUME.md) para os pré-requisitos e [as notas desta versão](docs/lume/RELEASE.md) para os resultados dos testes.

```powershell
Set-Location android
.\gradlew.bat :app:assembleDev :app:testDevUnitTest :app:lintDev
node tools/test-websdk-next.cjs
```

A edição atual é uma adaptação do [Square 2.13.1](https://github.com/Lelonio/Square/tree/v2.13.1) de Lelonio. Consulte a [licença GPL v3](android/LICENSE) e os [créditos dos componentes](android/README.md).
