# PainelLED

App Android em português para painéis de LED com a placa **RHX8-Q2C**. Ele se conecta direto na rede Wi-Fi da placa. Não usa internet e não tem anúncios.

*(English: open-source Android app, in Portuguese, for LED signs with the RHX8-Q2C Wi-Fi controller.)*

## O que ele faz

- Várias mensagens, cada uma com cor, letra, tamanho, posição e movimento (rolando, parada ou piscando)
- Dias e horários para cada mensagem aparecer
- Hora no painel
- Ligar, desligar, brilho, relógio e agenda da placa
- Vários painéis no mesmo celular
- Salvar e abrir a lista de mensagens, para passar a outro celular
- Cópia de segurança do que está na placa e tela de diagnóstico, sem senhas

## Antes de usar

- **Foi testado em um só tipo de painel:** placa RHX8-Q2C, 96 × 16 pontos. Em outros modelos ou tamanhos pode não funcionar.
- **Cada envio substitui tudo o que está no painel.** As mensagens que já estão na placa não podem ser editadas pelo app: é preciso escrevê-las de novo.
- Antes do primeiro envio, o app salva uma cópia do conteúdo atual da placa. Mesmo assim, anote suas mensagens. Esta versão não tem botão para devolver essa cópia à placa.
- É preciso saber a senha da placa, a mesma usada no aplicativo do fabricante.
- A placa não se conecta ao roteador: o celular precisa estar perto dela.
- O app não altera firmware, senha nem parâmetros de tela.
- Use em painéis seus ou com autorização do dono. O app é oferecido sem garantia.

Este projeto é independente e não tem ligação com o fabricante da placa nem com o aplicativo RHXPlus.

## Instalar

1. Em **Releases**, baixe o arquivo `.apk` no celular (Android 7 ou mais novo).
2. Abra o arquivo e autorize a instalação, se o Android pedir.
3. Conecte o celular ao Wi-Fi da placa (o nome começa com `RHX8-Q2C`). Se o Android avisar que a rede não tem internet, continue conectado.
4. No app, toque em **Testar conexão**.
5. Crie as mensagens e toque em **Enviar para o painel**.

Deu problema? Abra uma *Issue* e conte o que apareceu. O **Diagnóstico** ajuda, mas confira o relatório antes de publicar: ele pode mostrar o nome da rede e os textos do seu painel.

## Montar o APK

O `build.sh` usa só o Android SDK, sem Gradle, em bash (no Windows, Git Bash). Ele espera em `~/android-sdk` as ferramentas 35.0.0, a plataforma android-35 e um JDK 21 em `jdk21`.

Crie a sua chave de assinatura em `keystore/painelled.keystore` (alias `painelled`) e deixe a senha na variável `PAINELLED_PW`. Depois:

    PUBLICO=1 bash build.sh

O APK sai na pasta `APKs`. Com outra chave, ele não instala por cima da versão publicada aqui.

## Código

- `app/`: o app
- `verif/bancada/`: testes contra uma placa simulada (`bash verif/bancada/testar.sh`)
- `verif/lista/`: teste do salvar e abrir lista

## Licença

[MIT](LICENSE). Partes do protocolo se baseiam no projeto [kpkpkp/rhx-led](https://github.com/kpkpkp/rhx-led), também MIT: veja `app/assets/LICENCA-RHX-LED.txt`. As letras têm licença própria, em `app/assets/fontes/`.
