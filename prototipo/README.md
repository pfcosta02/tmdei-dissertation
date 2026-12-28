# Sonda do Sono

Protótipo Android, versão 0.1.0, para testar a integração entre Xiaomi Smart Band 10, Mi Fitness e Health Connect. Trabalha com dados reais do telefone onde é instalado. Sem conta própria, servidor ou dados de demonstração. O protótipo lê apenas sono. Não avalia a exatidão clínica da pulseira e não recomenda tratamentos.

## Instalar

Usa o APK assinado de ensaio ou compila o projeto no teu computador. Para uma recolha de várias semanas, é preferível compilar localmente desde o início e guardar a mesma chave de assinatura para as atualizações. O APK fornecido usa uma assinatura de teste. A compilação de desenvolvimento usa outro identificador, para permitir que as duas versões coexistam sem perder dados. Autorizações e histórico são separados. Não conduzas a mesma série de medições com as duas instalações sem registar a mudança.

- APK fornecido — copia o ficheiro para o telemóvel e abre-o, ou usa ADB com o telefone autorizado por USB.
- Código — abre a pasta SleepDataProbe no Android Studio. Usa JDK 17 ou 21, SDK Android 36 e Build Tools 35.0.0. O Gradle Wrapper está incluído. A primeira compilação e os testes precisam de acesso à Internet.
- Telefone — Android 9 ou superior com Health Connect disponível e atualizado. Confirma que o Mi Fitness tem permissão para escrever sono. O pedido de leitura da Sonda é independente.

Comandos para Linux, a partir da pasta que contém o APK ou o projeto, conforme aplicável.

```bash
adb install SondaDoSono-0.1.0.apk
# Alternativa para desenvolver e instalar localmente
cd SleepDataProbe
./gradlew :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:installDebug
```

O identificador do APK de ensaio é pt.sonda.sono. O de desenvolvimento termina em .dev. Se o sistema recusar a atualização por assinatura diferente, exporta os dados antes de ponderar remover qualquer instalação. A desinstalação apaga o histórico privado.

## Primeira leitura

1. Abre **Sono**, concede a leitura das sessões de sono e toca em **Ler agora**. O simples ato de abrir a Sonda não inicia uma consulta.
2. Verifica as datas de início e fim e o pacote de origem. O registo pode vir de outra aplicação. Compara-o com a entrada da mesma noite no Health Connect. O modelo do dispositivo só aparece se a origem o preencher.
3. Procura as fases e abre **Ver detalhes técnicos**. Regista a duração total da sessão, o número de segmentos e o tempo estimado a dormir quando for calculável.
4. Faz outra leitura. Se os dados não mudaram, as contagens de sessões novas e atualizadas deverão ser zero. A segunda tentativa permanece registada.
5. Se a noite faltar, regista **Registar abertura do Mi Fitness** em Ensaio e abre tu mesmo o Mi Fitness. O botão só regista o momento. Sincroniza, volta à Sonda e repete a leitura. A presença de uma sesta ou de uma noite antiga não confirma a noite em falta.
6. Se não surgir qualquer sessão, verifica os registos de Sono no próprio Health Connect, as permissões de origem e de leitura e a janela de 72 horas. Distingue uma consulta bem-sucedida vazia de um erro ou de uma permissão em falta.

## Ensaio de pelo menos 14 noites

Antes de começar, regista no diário as versões de Android, Health Connect, firmware e Mi Fitness, o modelo do telefone, o fuso horário e os horários fixados para a análise. Por exemplo, 09h00, 13h00 e 18h00. Distingue antecipadamente os dias habituais de falhas provocadas.

- **Ensaio** permite ativar consultas automáticas com intervalo previsto de 30 minutos, quando o sistema autoriza leituras em segundo plano. A primeira consulta está prevista para depois desse intervalo. Faz uma leitura manual inicial. O Android pode atrasar as consultas. Confirma no histórico a cadência efetiva. Não forces a paragem da aplicação.
- Se o telefone não suportar este modo, consulta manualmente nos horários definidos e regista a limitação. A permissão de segundo plano é opcional. Se for revogada, para o agendamento e volta a ativá-lo quando quiseres retomar.
- Preenche uma nota antes de veres o resultado da pulseira, por exemplo, «Noite 28/29, deitar 23h30, adormecer 00h00, despertar 07h15, levantar 07h40, uso habitual». Regista aberturas do Mi Fitness e falhas induzidas separadamente.
- Testa manhãs sem abrir o Mi Fitness, uma noite sem Internet e a recuperação de permissões. Para estudar edições usa apenas um registo de teste separado. A app não altera dados do Health Connect.
- Para cada oportunidade verifica se, até à hora prevista, a aplicação já tinha lido o início, fim e duração da sessão principal correta. Apresenta a fração de oportunidades habituais cobertas e as falhas provocadas à parte. O limiar técnico de 80% é provisório. Não preencher retroativamente lacunas com consultas posteriores. Esta classificação é manual.

## Como interpretar o histórico

A consulta é paginada e abrange uma janela móvel de 72 horas. Mostra todas as origens. As fronteiras da janela podem afetar sessões que a atravessam. Não se somam sessões sobrepostas de diferentes fontes. Ausência numa leitura posterior não prova eliminação. O protótipo não usa o registo incremental de eliminações.

**Sono** mostra o resultado da última consulta. **Leituras** mostra as últimas 100 tentativas. **Ensaio** mostra as 50 notas mais recentes. A exportação inclui o histórico completo. Cada versão de um registo é identificada pelo pacote de origem, identificador do Health Connect e conteúdo observado, incluindo metadados. Uma alteração de metadados também pode gerar uma revisão. Se a origem substituir o identificador, haverá outro registo.

Duração da sessão = fim menos início. O tempo estimado a dormir soma leve, profundo, REM e sono sem fase. Só é apresentado se a sequência cobrir todo o intervalo sem sobreposições e sem segmentos desconhecidos. Tempo acordado e fora da cama não entram na soma. O ecrã apresenta minutos inteiros. A exportação preserva os instantes e as durações em milissegundos.

## Exportação e privacidade

Em **Ensaio**, escolhe **Exportar JSON**. Seleciona uma pasta local privada. A Sonda não tem permissão de Internet. Um fornecedor externo escolhido no seletor de ficheiros pode sincronizar a exportação. O JSON é texto simples com horários, identificadores, modelo do telefone e notas. Não o publiques nem o coloques no Git. Não partilhes identificadores ou notas pessoais para pedir ajuda. **Apagar dados locais** interrompe o agendamento e limpa a base de dados da Sonda. Não remove exportações nem altera a fonte.

- attempts contém modo, início da janela, hora do pedido, hora da observação, resultado e versionRefs. Uma tentativa sem permissão não representa uma noite sem sono.
- versions contém as versões distintas. Usa ref para as ligar a cada tentativa. firstSeenAt é a primeira leitura daquela versão. recordFirstSeenAt é a primeira do registo. modifiedAt pertence à origem. Os instantes estão em UTC. A interface usa o fuso atual do telefone.
- events contém as notas e os instantes registados pelo utilizador.

O script opcional usa apenas a biblioteca padrão de Python 3 e não imprime notas. Mostra a última versão observada por registo, incluindo sessões históricas. Não calcula cobertura automaticamente, porque não sabe qual a noite principal nem que cenários foram induzidos.

```bash
python3 tools/resumo.py /caminho/para/sono-AAAA-MM-DD.json
python3 -B -m unittest discover -s tools
```

A primeira leitura de uma noite antiga mede o tempo até à observação, incluindo o período anterior à instalação. Não a uses para estimar o atraso da sincronização. Para medir esse atraso, compara uma última consulta sem sessão e a primeira com sessão, nas mesmas condições.

## Implementação

Kotlin e Compose, SDK Health Connect, WorkManager e SQLiteOpenHelper. A pequena base local guarda tentativas, versões e notas. Não inclui medições cardíacas, SpO2 ou pontuação de sono proprietária. O objetivo é verificar primeiro a disponibilidade temporal das sessões e fases.

Documentação técnica — [Health Connect](https://developer.android.com/health-and-fitness/health-connect/get-started), [sessões de sono](https://developer.android.com/health-and-fitness/health-connect/features/sleep-sessions), [leitura em segundo plano](https://developer.android.com/health-and-fitness/health-connect/read-data) e [execução periódica](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work).
