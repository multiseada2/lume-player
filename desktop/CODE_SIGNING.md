# Assinatura Windows do Lume

O projeto não possui certificado configurado nem aprovação SignPath confirmada. Sem um certificado, os arquivos continuam sem assinatura. O editor desejado é multiseada. O Windows exibirá a identidade validada da organização ou pessoa constante do certificado.

## Preparação no computador ou runner protegido

1. Obtenha um certificado de assinatura de código de uma autoridade certificadora. Para certificados em token ou HSM, instale o provedor criptográfico exigido pela autoridade. A chave privada permanece no dispositivo ou serviço protegido.
2. Disponibilize o certificado no armazenamento CurrentUser/My do usuário do runner. Não adicione PFX, senha ou chave ao repositório. Se o provedor fornecer PFX importável, faça a importação em uma etapa protegida e remova o certificado ao terminar. Nunca habilite essa etapa em pull requests externos.
3. Defina LUME_SIGNING_THUMBPRINT com a impressão digital do certificado. Opcionalmente defina LUME_SIGNING_TIMESTAMP para o serviço RFC 3161 da autoridade. O padrão é timestamp.digicert.com. A variável seleciona um certificado existente, não cria identidade.
4. Execute cargo build --release --locked -p rustify na pasta desktop. Execute ./scripts/package-windows.ps1 no PowerShell com o SDK Windows disponível. O script assina e verifica o portátil, incorpora esse portátil completo em um launcher sem assinatura e assina o instalador. A assinatura da cópia instalada é preservada.
5. Verifique com Get-AuthenticodeSignature os dois executáveis e o Lume.exe extraído pelo instalador. Ambos devem indicar Valid e apresentar certificado de timestamp. Calcule os SHA256 somente depois de assinar.

O workflow de teste usa uma única cópia do executável no instalador sem assinatura. O empacotador só incorpora uma cópia separada quando usa Authenticode. Para assinar no GitHub, use um runner com acesso ao certificado/HSM em um GitHub Environment protegido e disponibilize LUME_SIGNING_THUMBPRINT na etapa de empacotamento. O workflow público de release ainda usa os nomes fixos exigidos pelo atualizador. Sua etapa de build chama o mesmo verificador de assinatura antes de gerar os checksums. A publicação exige acionamento próprio e não foi executada nesta tarefa.

Assinatura não garante ausência de alertas do Defender ou SmartScreen. Nenhuma reputação ou identidade de terceiros é transferida ao Lume.
