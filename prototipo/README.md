# Sonda do Sono

Protótipo Android, versão 0.2.0, para testar a integração entre Xiaomi Smart Band 10, Mi Fitness e Health Connect. Trabalha com dados reais do telefone onde é instalado. Sem conta própria, servidor ou dados de demonstração. O protótipo lê apenas sono. Não avalia a exatidão clínica da pulseira e não recomenda tratamentos.

## Atualizar sem perder a primeira noite

Na 0.1.0, exporta primeiro o JSON. Instala o APK 0.2.0 por cima da edição de ensaio 0.1.0 (pt.sonda.sono). Mantêm-se o certificado de ensaio, a base SQLite, o identificador do trabalho periódico e as preferências. Não desinstales a app nem apagues os dados. O JSON é para análise, não é uma cópia que possas reimportar pela interface. Se o Android pedir para desinstalar, cancela e verifica qual a edição instalada.

Em **Leituras**, confirma que o histórico continua presente. Em **Ensaio**, verifica o estado das consultas automáticas e das permissões. A atualização não envia dados, não exige novos acessos e não abre o Mi Fitness. Não uses a compilação debug em substituição da versão instalada.

## O que mudou na 0.2.0

- **Plano** apresenta um calendário fixo de 14 noites (29/12/2026 a 12/01/2027) com a hora de Lisboa. Escolhe a noite pelas datas. O botão Hoje considera que uma noite começa às 19h00 para fins de navegação. Fora do intervalo, aponta para o primeiro ou último dia.
- Há um diário com as quatro horas no formato HH:MM. Guarda-o antes de consultar a pulseira. Uma correção fica como novo evento. Se faltar uma hora, usa uma nota em **Ensaio**. Os rascunhos não substituem o registo guardado.
- Os botões de abertura do Mi Fitness e de alteração de ligações apenas registam o instante declarado. A Sonda não deteta essas ações sozinha. Os testes de conectividade ficam separados das dez noites habituais.
- **Atualizar histórico local** não inicia uma consulta de sono. Em **Plano**, escolhe manualmente a sessão principal, pelo horário. Só se apresentam registos de com.xiaomi.wearable que terminam na data de despertar. Em caso de dúvida, deixa a sessão por confirmar e revê o JSON. É possível anular e corrigir a seleção.
- Para a sessão selecionada, a app mostra as primeiras leituras manual e periódica, bem como a disponibilidade até às 09h00, 13h00 e 18h00. A análise percorre o histórico completo, mesmo que o separador Leituras apresente apenas as últimas 100 consultas. A avaliação é descritiva e deve ser revista face aos eventos reais.
- Os códigos são A (automática sem intervenção registada), I (automática após intervenção), M (só manual), C (sem oportunidade de leitura útil), F (consulta válida sem a sessão a tempo) e R (rever a seleção ou a falha). Um traço significa horário futuro. Uma consulta manual mesmo vazia ou uma abertura registada desde as 00h00 de Lisboa até à primeira leitura automática contam como intervenção. Verifica as notas em caso de uso do telemóvel depois da meia-noite antes de dormir.
- O JSON permanece compatível com schema 1. Inclui a versão, o plano e o relatório por noite (nightlyReport). Os novos eventos têm kind e, se registados em Plano, night, scenario e eventualmente fields. A seleção em vigor serve para identificar a noite. As leituras mantêm a ligação à versão observada em cada tentativa. O relatório nunca transforma uma primeira leitura tardia num sucesso anterior.
- O horário de leitura mede a disponibilidade observada pela Sonda. A causa de uma demora ou a hora exata da sincronização não podem ser determinadas só com estes registos.

## Instalar

Usa o APK assinado de ensaio ou compila o projeto no teu computador. Para uma recolha de várias semanas, é preferível compilar localmente desde o início e guardar a mesma chave de assinatura para as atualizações. O APK fornecido usa uma assinatura de teste. A compilação de desenvolvimento usa outro identificador, para permitir que as duas versões coexistam sem perder dados. Autorizações e histórico são separados. Não conduzas a mesma série de medições com as duas instalações sem registar a mudança.

- APK fornecido — copia o ficheiro para o telemóvel e abre-o, ou usa ADB com o telefone autorizado por USB.
- Código — abre a pasta SleepDataProbe no Android Studio. Usa JDK 17 ou 21, SDK Android 36 e Build Tools 35.0.0. O Gradle Wrapper está incluído. A primeira compilação e os testes precisam de acesso à Internet.
- Telefone — Android 9 ou superior com Health Connect disponível e atualizado. Confirma que o Mi Fitness tem permissão para escrever sono. O pedido de leitura da Sonda é independente.

Comandos para Linux, a partir da pasta que contém o APK ou o projeto, conforme aplicável.

```bash
adb install -r SondaDoSono-0.2.0.apk
# Alternativa para desenvolver e instalar localmente
cd SleepDataProbe
./gradlew :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:installDebug
```

O identificador do APK de ensaio é pt.sonda.sono. O de desenvolvimento termina em .dev. Se o sistema recusar a atualização por assinatura diferente, exporta os dados antes de ponderar remover qualquer instalação. A desinstalação apaga o histórico privado.

## Primeira leitura fora do horário do teste

1. Abre **Sono**, concede a leitura das sessões de sono e toca em **Ler agora**. O simples ato de abrir a Sonda não inicia uma consulta.
2. Verifica as datas de início e fim e o pacote de origem. O registo pode vir de outra aplicação. Compara-o com a entrada da mesma noite no Health Connect. O modelo do dispositivo só aparece se a origem o preencher.
3. Procura as fases e abre **Ver detalhes técnicos**. Regista a duração total da sessão, o número de segmentos e o tempo estimado a dormir quando for calculável.
4. Faz outra leitura. Se os dados não mudaram, as contagens de sessões novas e atualizadas deverão ser zero. A segunda tentativa permanece registada.
5. Se a noite faltar, regista **Registar abertura do Mi Fitness** em Ensaio e abre tu mesmo o Mi Fitness. O botão só regista o momento. Sincroniza, volta à Sonda e repete a leitura. A presença de uma sesta ou de uma noite antiga não confirma a noite em falta.
6. Se não surgir qualquer sessão, verifica os registos de Sono no próprio Health Connect, as permissões de origem e de leitura e a janela de 72 horas. Distingue uma consulta bem-sucedida vazia de um erro ou de uma permissão em falta.

## Protocolo de 14 noites

A primeira observação (28/29 de dezembro) é exploratória. Nas 14 noites seguintes usa a ficha diária do PDF e mantém a mesma instalação e o agendamento de 30 minutos. Regista as versões do sistema, firmware e aplicações e as alterações que ocorram. Mantém o sono habitual e não interrompas ligações de que dependas.

1. Noites 01–05 e 10–14. Deixa Bluetooth e Internet ligados. Não abras o Mi Fitness nem uses Ler agora até às 09h00. Às 09h05 ou depois de acordar, atualiza o histórico local. Se não houver sessão, faz uma leitura manual e repete 30 minutos depois caso necessário. Abre o Mi Fitness só após estes passos, a partir das 11h00.
2. Noites 06–07. Regista e abre o Mi Fitness ao acordar. Evita leituras manuais até às 11h00 ou até uma hora após o despertar, se for mais tarde.
3. Noite 08. Mantém o Bluetooth ligado e corta apenas a Internet. De manhã, lê antes de a repor e após 15 e 30 minutos. Só depois abre o Mi Fitness.
4. Noite 09. Desliga apenas o Bluetooth. Lê antes da reposição e após 5, 15, 30 e 60 minutos. Só depois abre o Mi Fitness.

Regista cada intervenção. No fim do teste de cada manhã, compara com a captura do Mi Fitness. Depois das 18h00, atualiza o histórico, confirma a sessão e exporta o JSON. Para a análise principal conta A às 09h00 nas dez manhãs habituais (limiar provisório de 8/10). Descreve os desvios e trata separadamente os testes de abertura e de interrupção das ligações. A disponibilidade posterior à abertura tem interpretação diferente.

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
