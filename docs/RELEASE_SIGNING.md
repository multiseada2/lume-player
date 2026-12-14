# Assinatura Release & Google Play Protect — Lume Player

## Por que o Play Protect alerta em APKs Debug?

Quando um APK é compilado com `assembleDebug`:
1. Ele vem com `android:debuggable="true"`.
2. Ele é assinado com uma chave efêmera de depuração (`CN=Android Debug`) diferente a cada máquina/ambiente.
3. Ele é instalado via sideload (fora da Google Play Store).

Por isso, o **Google Play Protect** solicita envio para verificação antes de permitir a instalação.

---

## Como gerar seu APK Release assinado (sem expor chaves no Git)

> **Regra de segurança:** NUNCA faça commit de arquivos `.jks` / `.keystore` nem de senhas no repositório. O `.gitignore` já bloqueia `*.jks`, `*.keystore` e `*.p12`.

### 1. Gerar sua keystore permanente (uma única vez)

No seu computador, rode:

```bash
keytool -genkeypair -v \
  -keystore lume-release.jks \
  -alias lume-release \
  -keyalg RSA -keysize 2048 -validity 10000
```

Guarde `lume-release.jks` e as senhas em um cofre seguro (gerenciador de senhas). **Se perder essa chave, não será possível atualizar o app por cima sem desinstalar.**

### 2. Configurar localmente em `local.properties` (fora do Git)

Adicione ao `local.properties` na raiz do projeto:

```properties
lume.release.storeFile=/caminho/seguro/lume-release.jks
lume.release.storePassword=SUA_SENHA_DA_KEYSTORE
lume.release.keyAlias=lume-release
lume.release.keyPassword=SUA_SENHA_DA_CHAVE
```

(Alternativamente, use as variáveis de ambiente `LUME_KEYSTORE_PATH`, `LUME_KEYSTORE_PASSWORD`, `LUME_KEY_ALIAS` e `LUME_KEY_PASSWORD` em CI/GitHub Actions Secrets.)

### 3. Compilar o APK Release otimizado (R8)

```bash
./gradlew :app:assembleRelease
```

O APK assinado será gerado em:
`app/build/outputs/apk/release/app-release.apk`

---

## Limitação honesta sobre o Play Protect

- Migrar de **Debug** para **Release assinado com keystore fixa** elimina os sinais de app de depuração e permite atualizações diretas mantendo a mesma assinatura.
- Na **primeira instalação via sideload** fora da Google Play Store, o Play Protect ainda pode pedir uma verificação única até catalogar o certificado/hash do APK.
- Para eliminar o aviso de sideload de forma definitiva em qualquer aparelho Android, o único caminho oficial do Google é distribuir via **Google Play Console** (faixa *Internal Testing* / *Closed Testing* / *Production*) com a assinatura gerenciada pelo Play App Signing.
