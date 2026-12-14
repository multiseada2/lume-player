<div align="center">

# ✨ Lume Player

**Um player de música Android que trata a sua biblioteca local com o capricho de um streaming.**

Fundo dinâmico que respira com a capa do álbum, pílula flutuante de vidro,
Live Updates na Now Bar e capas completadas automaticamente.

![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Versão](https://img.shields.io/badge/vers%C3%A3o-0.1.0-blue?style=for-the-badge)
![Status](https://img.shields.io/badge/status-em%20desenvolvimento-orange?style=for-the-badge)

</div>

---

## 🎧 O que é o Lume

O Lume é um player de música **nativo** para Android, construído em Kotlin e
Jetpack Compose, pensado para quem ainda guarda a própria biblioteca no aparelho
e quer uma experiência no nível dos grandes streamings — sem depender deles.

A interface segue uma regra simples: **vidro só no que flutua**. A navegação e o
mini-player vivem numa pílula de vidro líquido sobre o conteúdo, enquanto a tela
"Tocando agora" muda de cor conforme a capa da música, sobre um fundo preto
AMOLED de verdade.

## 🚀 Funcionalidades

- 📚 **Biblioteca offline completa** — músicas, álbuns, artistas e busca direto
  do MediaStore, com permissão guiada e linguagem simples
- 🎨 **Fundo dinâmico pela capa** — paleta extraída da arte do álbum com
  degradê animado na tela "Tocando agora"
- 🫧 **Pílula flutuante de vidro** — navegação e mini-player em liquid glass
  (Haze + AGSL), com refração e brilho de borda, só nos elementos flutuantes
- ▶️ **Reprodução local com Media3** — MediaSession completa, fila, controles
  do sistema e do fone
- 🔔 **Live Updates (Android 16)** — notificação promovida com progresso,
  pronta para a Now Bar dos Galaxy, com fallback para notificação de mídia comum
- 🖼️ **Completar capas automaticamente** — busca capa, artista e álbum no
  MusicBrainz + Cover Art Archive (com reserva no iTunes), sempre com prévia
  antes de aplicar e cache local em Room
- 🟢 **Arquitetura pronta para o Spotify** — módulo atrás de interface, tela de
  conexão pronta para o App Remote SDK (requer Premium e client ID próprio)

## 🛠️ Stack

| Camada | Tecnologia |
| --- | --- |
| Linguagem | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Reprodução | Media3 (ExoPlayer + MediaSession) |
| Vidro | Haze (blur) + AGSL RuntimeShader |
| Cor dinâmica | AndroidX Palette |
| Banco local | Room |
| Metadados | MusicBrainz, Cover Art Archive, iTunes Search |
| Mínimo / alvo | Android 10 (API 29) / API 36 |

## 🏗️ Arquitetura

```
app/src/main/java/com/joao/lume/
├── data/          # MediaStore, Room, enriquecimento de metadados
├── domain/        # modelos da biblioteca
├── playback/      # serviço Media3, Live Updates, controlador
├── spotify/       # interface do Spotify (App Remote na próxima etapa)
├── ui/            # telas Compose, tema, vidro, componentes
└── future/        # contratos da etapa 2 (letras, widget, equalizador)
```

## 📦 Como compilar

Requer JDK 17 e Android SDK (platform 36 + build-tools 36).

```bash
git clone https://github.com/multiseada2/lume-player.git
cd lume-player
./gradlew assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/`.

> Para a integração com o Spotify, crie um app em
> [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard),
> copie o Client ID para `local.properties` (`spotify.client.id=...`, veja
> `local.properties.example`) e gere um novo build. A reprodução pelo Spotify
> exige conta Premium e o app oficial instalado.

Notas detalhadas de build estão em [`docs/build-notes.md`](docs/build-notes.md)
e o andamento do projeto em [`PROGRESS.md`](PROGRESS.md).

## 🗺️ Roadmap

- [x] Biblioteca offline + reprodução local
- [x] Fundo dinâmico, pílula de vidro e mini-player
- [x] Live Updates / Now Bar
- [x] Completar capas e metadados com prévia
- [ ] Spotify de verdade (App Remote + Web API)
- [ ] Letras sincronizadas (LRCLIB)
- [ ] Widget (Glance)
- [ ] Equalizador, crossfade e temporizador de sono
- [ ] Editor manual de metadados e capas

## 📄 Licença

Projeto pessoal em desenvolvimento. Todos os direitos reservados por enquanto.

<div align="center">

Feito com Kotlin, Compose e um monte de skills de design. 🎶

</div>
