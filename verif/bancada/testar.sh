#!/bin/bash
# Testa o envio contra uma placa simulada. Nada vai para uma placa de verdade.
cd "$(dirname "$0")/../.."
SDK="$HOME/android-sdk"; J="$SDK/jdk21/bin"; O=verif/bancada/out; A=app/src/com/painelled/app
SEP=":"; case "$(uname)" in MINGW*|MSYS*) SEP=";";; esac
rm -rf "$O"; mkdir -p "$O"
"$J/javac" -nowarn -encoding UTF-8 -d "$O" -cp "$SDK/platforms/android-35/android.jar" \
  $(find verif/bancada/src -name '*.java') $A/{Backup,Control,Crypto,Programa,Protocol,Relogio,Restaurar}.java || exit 1
# as classes simuladas (android.*) vêm antes das do SDK; as partes não dependem umas das outras
roda() { "$J/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$O$SEP$SDK/platforms/android-35/android.jar" "com.painelled.app.$@" > "$O/$1$2.log" 2>&1 & }
[ -f particular/restauracao.bin ] && roda TesteFormato
for t in TesteHorario TestePeriodo TesteRelogio TesteReuso TesteAgenda; do roda $t; done
roda Teste msg msgparado msgpisca msgruim
roda Teste normal semE1 senha outro
roda Teste msglonga hora agenda
wait
grep -hE "^==|erros=|identic|RESULTADO|Exception|ERRO" "$O"/*.log
