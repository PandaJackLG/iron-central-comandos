# Iron — Central de Comandos (Android)

Casca Android leve da web completa:
**https://iron-central-comandos.orbitatenno.workers.dev**

- Nome: **Iron — Central de Comandos** · pacote
  `com.iron.centralcomandos` · Android 8.0+ (API 24)
- Orientação livre: retrato e paisagem, sem travar e sem recriar a
  tela ao girar.
- Abre logado (sessão persistente por cookie), atualiza junto com a
  web sem republicar o APK — nenhuma mídia pesada embutida.
- Links de fontes oficiais abrem no navegador; a central fica no app.
- Ícone e splash: Muse Ultron (armadura vermelha/dourada).

## Baixar

https://github.com/PandaJackLG/iron-central-comandos/releases/latest/download/iron-central-comandos.apk

Instale o arquivo baixado (permita "instalar apps desconhecidos" só
nessa instalação).

## Build

`./build-manual.sh` — sem Gradle: javac (JDK 17) +
aapt2/d8/zipalign/apksigner (build-tools 34), mesmo padrão do
Muralha/Órbita. Assinatura com `iron.keystore` local (não vai para
o repo).

O código-fonte da central vive no espaço `iron-central-de-comandos`;
a web é sincronizada dele para `~/workspace/iron-web/` e publicada
no Cloudflare (Worker + Durable Object/SQLite, plano gratuito).
