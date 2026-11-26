# Linkscanner: documentação do projeto

**Atualizado em:** 25/11/2026
**Disciplina:** Maturidade em Desenvolvimento de Software
**Grupo:** Lucas Correia, Cauã Castro, Maycon Douglas, Lucas Itaparica, Samuel Feliciano, Eduardo Texeira
**Base:** documento "Levantamento de Requisitos - Maturidade de Software" (versão mais recente do grupo)

Este arquivo existe para que qualquer membro do grupo consiga entender o que já foi feito,
por que foi feito assim, o que falta e por onde continuar.

---

## 1. Resumo em um minuto

**Já existe e funciona**
- Um **motor de análise de links** em Kotlin (pasta `src/`), com **43 testes automatizados**, validado no GitHub Codespaces (Java 21, `BUILD SUCCESSFUL`).
- Cliente do **Google Safe Browsing v5** (`urls:search`), testado com respostas simuladas.
- Uma ferramenta de linha de comando para testar links manualmente.

**Ainda não existe**
- O **aplicativo Android** (telas, navegação, Room, notificações, Agente LinKiller).
- Duas peças de rede do motor: o **expansor de links encurtados** (RF02) e o **inspetor de host** (DNS, certificado TLS, idade do domínio). **Sem elas, nenhum link é classificado como Confiável** (veja a seção 8).

**Decisão que o grupo precisa confirmar**
- Manter **Kotlin nativo** (recomendado) ou migrar para Flutter (seção 2).

---

## 2. Decisão de tecnologia: Kotlin nativo ou Flutter

Durante a conversa com o assistente chegou a ser considerado migrar para Flutter por "flexibilidade".
**O documento de requisitos atualizado contradiz isso**, e a recomendação é **manter Kotlin nativo**:

1. O documento declara **"Tecnologia: Kotlin"** e a estrutura de pastas é "Kotlin / Android Studio".
2. Os 8 itens do mapeamento acadêmico são APIs Android nativas: Activity, Fragment, ViewModel,
   `setOnClickListener`, `Intent.ACTION_SEND`, `NotificationManager`, WorkManager, Room, ProgressBar.
   Em Flutter nenhum deles seria usado como está escrito.
3. O motor teria de ser reescrito em Dart.
4. A bolinha flutuante (RF06/RF07) e a leitura da tela exigem código **nativo Android (Kotlin)**
   mesmo em Flutter. Ou seja, não se escapa do Kotlin.
5. O perfil do time é "conhecimento básico de Mobile e Kotlin" com objetivo de aprender mais Kotlin.
6. O documento prevê demonstração em emulador ou celular **Android**; a "flexibilidade" de rodar em iOS
   não ajudaria, porque no iOS não existe overlay nem leitura de tela de outros apps.

**Consequência: nada do que foi feito precisa ser descartado.** O motor atual vira diretamente as camadas
`domain` e `data/remote` do app Android. Se o grupo ainda quiser Flutter, confirmem antes com o professor
se o mapeamento acadêmico aceita a troca.

---

## 3. O que foi feito

### 3.1 Análise do protótipo do Figma

O Figma Make gerou um **site em Next.js + React + Payload CMS**, e não um app. Não há Kotlin nem XML.
Por isso do protótipo foram aproveitados **somente**:

- o **visual** (cores, tipografia, layout das 5 telas: Início, LinKiller, Histórico, Alertas, Configurações; imagens do mascote);
- as **regras de detecção** do arquivo `link-security.ts` (portadas para Kotlin).

Foi **descartado**: Payload CMS, base interna de ameaças, o texto "sem API externa" e o nome "LinkGuard".
O nome do projeto é **Linkscanner**, e a fonte de ameaças é o **Google Safe Browsing v5**, como no documento.

### 3.2 O motor em Kotlin: arquivos e responsabilidades

Pasta `src/main/kotlin/com/linkscanner/`:

| Arquivo | Responsabilidade | Requisito |
|---|---|---|
| `domain/LinkParser.kt` | Interpreta a entrada: link puro, domínio sem protocolo, hiperlink HTML/Markdown, texto com link dentro (caso do Compartilhar). Rejeita `javascript:`, `ftp:` etc. com mensagem de validação | RF01 |
| `domain/StaticLinkAnalyzer.kt` | Heurísticas sem rede: HTTPS, `@` escondendo domínio, IP no lugar de domínio, encurtadores, TLD de risco, subdomínios demais, termos de golpe, imitação de marca, Unicode/Punycode, texto do link diferente do destino | RF03, RF04 |
| `domain/BrandCatalog.kt` | Lista de marcas e domínios oficiais (Nubank, Itaú, Correios, gov.br, etc.) | RF03 |
| `domain/Similarity.kt` | Distância de Levenshtein e "esqueleto" que desfaz trocas por símbolos e letras parecidas (ex.: `paypa1`) | RF03 |
| `domain/UrlClassifier.kt` | Orquestra tudo: expande redirecionamentos, reanalisa o destino final, coleta sinais de rede e consulta o Safe Browsing **em paralelo**, e devolve **exatamente um status** com os motivos | RF02, RF03, RF04 |
| `domain/Ports.kt` | Interfaces (`UrlExpander`, `HostInspector`, `ThreatSource`) que separam o motor da rede | Arquitetura |
| `domain/Models.kt` | `ScanResult`, `SecurityReason`, `SecurityStatus` | RF03, RF04 |
| `data/remote/SafeBrowsingApi.kt` | Interface Retrofit do método `urls:search` da API v5 | Mapeamento 5 e 6 |
| `data/remote/SafeBrowsingThreatSource.kt` | Usa a API, respeita o `cacheDuration` da resposta e trata erros sem travar | Mapeamento 5 e 6 |
| `Cli.kt` | Teste manual pelo terminal | Apoio |

### 3.3 Regras de classificação (RF03)

| Status | Quando |
|---|---|
| **Fraude** | O Safe Browsing marcou o link; letras trocadas por símbolos ou alfabetos misturados; texto do link enganoso; ou pontuação de risco >= 70 |
| **Suspeito** | Pontuação >= 25, **ou** a verificação ficou incompleta (o motor nunca diz "Confiável" sem confirmar) |
| **Confiável** | Pontuação < 25 **e** reputação consultada **e** HTTPS com certificado válido **e** DNS resolvido |

Cada motivo tem um código, um texto em português, uma gravidade e uma pontuação. Os textos alimentam
a justificativa visual do RF04.

### 3.4 Mudanças em relação às regras do protótipo

O protótipo do Figma foi usado como ponto de partida, mas foram feitos ajustes por falsos positivos
e para atender ao RF03:

1. **Domínios com acento** (`ação.com.br`) deixaram de ser Fraude automática. Só alfabetos misturados
   (ex.: letra cirílica com latinas) ou alfabeto não latino pesam.
2. **Imitação de marca em dois níveis**, como o RF03 pede: trocar por símbolos (`paypa1`) ou errar uma letra
   de marca longa (`paypall`) é Fraude; marca curta (`apple`, `caixa`, `itau`) com pequena diferença é só Suspeito.
3. A comparação de marca é **por palavra inteira**, e não por trecho. Isso evita que `pineapple.com`
   seja confundido com `apple.com` (bug encontrado e corrigido durante os testes).
4. Termos como "pix" só pesam **fora** de domínios oficiais (`nubank.com.br/pix` não é marcado).
5. O texto do hiperlink `www.itau.com.br` apontando para `itau.com.br` não é mais tratado como enganoso.
6. Sem protocolo digitado, o padrão é `https://`.
7. **Novo (não existia no protótipo):** expansão de redirecionamentos (RF02), consulta ao Safe Browsing,
   regra de "nunca Confiável sem verificar", detecção de domínio oficial usado como enfeite
   (`nubank.com.br.golpe.xyz`).

### 3.5 Empacotamento e ambiente

- Projeto **Gradle** (Kotlin 2.1.20) com **Gradle Wrapper 8.11.1**, para rodar sem instalar nada além do Java.
- Teste manual: `./gradlew run --args="https://exemplo.com"`.
- README com passo a passo para o Codespaces.

### 3.6 Problema encontrado no Codespaces (já resolvido)

Os Codespaces atuais vêm com **Java 25**, e o Gradle 8.11.1 só funciona até o **Java 23**.
O erro aparece como `What went wrong: 25.0.x` seguido de `BUILD FAILED`.
Solução: instalar e ativar o Java 21 com SDKMAN (passo a passo no README).
Depois disso o build passou (Java 21.0.9, `BUILD SUCCESSFUL`).

---

## 4. Tecnologias: para que serve cada uma

| Tecnologia | Para que serve no Linkscanner | Onde aparece | Situação |
|---|---|---|---|
| **Kotlin** | Linguagem de todo o projeto | Mapeamento 1 | Em uso |
| **Gradle + Wrapper** | Compila, baixa dependências e roda testes (seção 5) | "kotlinc ou gradle" do documento | Em uso |
| **kotlinc** | Compilador de linha de comando. Usado apenas para validar o código rapidamente; **não gerencia dependências** | "kotlinc ou gradle" do documento | Uso pontual |
| **Kotlin Coroutines** | Faz DNS, TLS e Safe Browsing ao mesmo tempo sem travar a tela | Mapeamento 5 e 7, RNF02 | Em uso |
| **Retrofit** | Monta a chamada HTTP ao Safe Browsing e converte o JSON | Mapeamento 5 | Em uso |
| **OkHttp** | Base do Retrofit; também fará a expansão de links encurtados e a leitura do certificado TLS | Mapeamento 5, RF02 | Dependência pronta; uso pendente |
| **Gson (converter)** | Converte o JSON da API em objetos Kotlin | Mapeamento 5 | Dependência pronta |
| **Google Safe Browsing API v5** (`urls.search`, chave de API) | Informa se a URL está em listas de phishing, malware ou software indesejado | Mapeamento 6, RF03 | Código pronto; falta a chave |
| **JUnit 4** | Testes automatizados (43) | Qualidade | Em uso |
| **Activity / Fragment / ViewModel** | Telas e estado da interface | Mapeamento 1 | Pendente |
| **ProgressBar + estados Loading/Success/Error** | Indicador de carregamento durante a análise | Mapeamento 7 | Pendente |
| **setOnClickListener / EditText** | Botão "Analisar" e campo de URL | Mapeamento 2, RF01 | Pendente |
| **Intent.ACTION_SEND + intent-filter** | Receber links compartilhados de outros apps | Mapeamento 2 | Pendente (o `LinkParser` já entende o texto recebido) |
| **Room (SQLite)** | Histórico local: entidade, DAO, inserir/consultar/excluir | Mapeamento 8, RF05 | Pendente |
| **SQLCipher (AES-256)** | Criptografa o banco do histórico | Especificação do banco | Pendente |
| **Android Keystore** | Guarda a chave de criptografia do banco | Especificação do banco | Pendente |
| **WorkManager + WorkRequest** | Reanalisar links do histórico em segundo plano, só com internet | Mapeamento 4 | Pendente |
| **NotificationManager / NotificationCompat** | Alertas fora do app | Mapeamento 3, RF05-B | Pendente |
| **WindowManager (overlay) + Foreground Service** | Bolinha flutuante do LinKiller | RF06, RF07, RNF06 a RNF08 | Pendente |
| **AccessibilityService** | Ler links que aparecem na tela do usuário | RF07 | Pendente |
| **GitHub Codespaces** | Rodar testes sem Android Studio | Apoio | Em uso |
| **Android Studio** | Desenhar telas XML, emulador, medir memória (RNF01) | Mapeamento 1 | Necessário para a fase do app |

**Observação sobre notificações do Android 13+:** é preciso pedir a permissão `POST_NOTIFICATIONS` em tempo de execução.

**Observação sobre Room + SQLCipher + Keystore:** o Keystore não entrega uma chave pronta para o SQLCipher.
O padrão usado é gerar uma senha aleatória, cifrá-la com uma chave que fica protegida no Keystore e guardar
só a versão cifrada. Confirmem na documentação da biblioteca SQLCipher para Android qual é a versão atual e como integrar com o Room.

---

## 5. Por que Gradle

1. **O documento já prevê:** "kotlinc ou gradle". O Gradle é a escolha que gerencia dependências; o `kotlinc` sozinho não baixa Retrofit, OkHttp nem JUnit.
2. **É o sistema de build do Android.** O Android Studio usa Gradle por baixo. Esse projeto poderá virar um **módulo** do app sem reescrever nada.
3. **Funciona sem Android Studio.** Como nem todo notebook do grupo roda o Android Studio, o motor pode ser compilado e testado só com Java e terminal, inclusive no Codespaces.
4. **O Wrapper (`gradlew`) fixa a versão (8.11.1).** Todos usam o mesmo Gradle e não precisam instalar nada além do Java.
5. **Um comando só:** `./gradlew test` compila e roda os 43 testes.

---

## 6. Rastreabilidade: requisitos x situação atual

Legenda: **Pronto** (no motor, testado), **Parcial** (existe uma parte), **Pendente**.

### Requisitos funcionais

| ID | Requisito | Situação | Observação |
|---|---|---|---|
| RF01 | Submissão de URL | **Parcial** | `LinkParser` valida e extrai o link. Falta a tela |
| RF02 | Expandir links encurtados | **Parcial** | O motor já usa o resultado da expansão. Falta o `OkHttpUrlExpander` que segue os redirecionamentos de verdade |
| RF03 | Classificar em Confiável / Suspeito / Fraude | **Parcial** | Regras prontas e testadas. Falta o inspetor de host (sem ele nada vira Confiável) |
| RF04 | Diagnóstico detalhado com motivos | **Parcial** | Motivos prontos em texto. Falta a tela |
| RF05 | Histórico de verificações (usuários autenticados) | **Pendente** | Ver inconsistência 7.3 sobre "autenticados" |
| RF05 (2º)* | Notificações de segurança | **Pendente** | |
| RF06 | Agente LinKiller (atalho fora do app) | **Pendente** | |
| RF07 | Proteção em segundo plano | **Pendente** | Depende de overlay e AccessibilityService |
| RF08 | Configurações (segundo plano, Agente, Modo Agente) | **Pendente** | |
| RF09 | Central de Ajuda ("Precisa de ajuda?") | **Pendente** | Telas com conteúdo estático sobre como identificar links suspeitos |

\* O documento tem **dois itens "RF05"** (ver 7.1).

### Requisitos não funcionais

| ID | Requisito | Situação | Observação |
|---|---|---|---|
| RNF01 | RAM menor que 50 MB em segundo plano | **Pendente** | Medir no app com o Profiler ou `adb shell dumpsys meminfo` |
| RNF02 | Resposta em até 2 s em 4G | **Parcial** | As verificações já rodam em paralelo, mas **faltam timeouts** (seção 8) |
| RNF03 | Disponibilidade de 99,9% do backend | **Pendente** | Ver 7.2: não existe backend hoje |
| RNF04 | Tráfego em HTTPS/TLS 1.3 | **Parcial** | Retrofit usa HTTPS para o Safe Browsing. Falta confirmar TLS 1.3 no dispositivo |
| RNF05 | Privacidade: só hashes SHA-256 no histórico global | **Pendente** | Ver 7.2 e 7.4 |
| RNF06 | Overlay com no mínimo 40 FPS, sem obstruir botões críticos | **Pendente** | |
| RNF07 | Overlay só renderiza sob evento | **Pendente** | |
| RNF08 | Ícone semitransparente, sem bloquear toques | **Pendente** | |

### Banco de dados

| Item | Situação |
|---|---|
| Room (tabela `analises`, `AnaliseDao`) | **Pendente** |
| SQLCipher AES-256 | **Pendente** |
| Chave no Android Keystore | **Pendente** |
| Banco no diretório privado do app | **Pendente** (é o padrão do Android; precisa só não exportar) |

---

## 7. Inconsistências no documento de requisitos (o grupo deve decidir)

1. **Dois requisitos com o ID RF05** (Histórico e Notificações). Sugestão de renumeração:
   RF05 Histórico, RF06 Notificações, RF07 Agente LinKiller, RF08 Proteção em segundo plano,
   RF09 Configurações, RF10 Central de Ajuda.
2. **Os RNF03, RNF04 e RNF05 pressupõem um backend** ("API backend", "uptime de 99,9%", "histórico global"),
   mas toda a arquitetura descrita chama o Safe Browsing **direto do app**. Ou o grupo cria um
   pequeno backend próprio (ex.: função na nuvem), ou reescreve esses RNFs para o cenário sem backend.
   Um backend também resolveria a chave de API exposta no app (ver 7.5). Não consegui confirmar que o
   Safe Browsing gratuito tenha garantia formal de disponibilidade; se houver backend próprio, o uptime passa a ser
   responsabilidade do grupo.
3. **RF05 pede histórico de "usuários autenticados", mas não há tecnologia de login no mapeamento**, e login
   se choca com o RNF05 (não associar URLs a identidades). Sugestão para o MVP: **histórico local sem login**.
4. **RNF05 x `urls.search`:** o método escolhido envia a **URL completa ao Google**. Isso é aceitável para
   o protótipo, mas deve ser dito explicitamente. O método `hashes.search` da mesma API é mais privado, mas
   o documento escolheu `urls.search`.
5. **Chave de API dentro do app** pode ser extraída de um APK. Para o protótipo: guardar em `local.properties`
   e `BuildConfig` (nunca no Git). Para qualquer uso além da demonstração: backend intermediário.
6. **Nome do pacote:** o documento usa `com.seuapp.linkscanner` (placeholder). O código atual usa `com.linkscanner`.
   Definam o nome final antes de criar o projeto Android.
7. **Nomes dos status:** o exemplo do documento usa `CONFIAVEL` / `SUSPEITO` / `FRAUDE`; o código usa
   `TRUSTED` / `SUSPICIOUS` / `FRAUD`. Basta converter ao salvar no Room (ou renomear o enum).
8. **Uso não comercial:** a justificativa do documento já diz "protótipo acadêmico não comercial".
   Mantenham essa frase e confirmem os termos vigentes da API antes de qualquer publicação.
9. **Android Studio x notebooks do grupo:** o documento pede emulador ou celular Android. Ao menos parte do grupo
   precisará de uma máquina que rode o Android Studio (ver seção 10).

---

## 8. Lacunas técnicas no que já foi feito

1. **`OkHttpUrlExpander` não existe.** É ele que segue o redirecionamento do `bit.ly` (HEAD, sem seguir automático, máximo de 10 saltos). (CONCLUÍDO)
2. **`HostInspector` real não existe:** DNS, certificado TLS (`Handshake.peerCertificates` do OkHttp) e idade do domínio via RDAP.
   **Consequência: hoje até `google.com` sai como Suspeito** ("verificação incompleta"), porque o motor se recusa a dizer Confiável sem confirmar.
   Para a demonstração prevista no documento (domínios "Confiáveis"), isso é obrigatório. (CONCLUÍDO)
3. **Não há tempo-limite global (RNF02).** Falta um prazo total (ex.: 2 s) e um prazo por etapa. Ao estourar, o resultado deve sair como "verificação incompleta" em vez de ficar travado. (CONCLUÍDO)
4. **Falta o `cacheValidoAte`** previsto no registro do Room. Hoje o cache do Safe Browsing fica só em memória e a data de validade não é exposta ao resultado.
5. **Falta mapear `ScanResult` para a entidade Room** (`urlOriginal`, `urlFinal`, `status`, `motivos`, `fonte`, `dataAnalise`, `cacheValidoAte`).
6. **Os textos dos motivos estão fixos no código.** Para o app, devem ir para `strings.xml`.
7. **A lista de marcas é um ponto de partida.** Pode gerar falso positivo em domínios legítimos que contêm o nome de uma marca. Deve ser revisada pelo grupo.
8. **Os testes usam rede simulada.** Nenhum teste chama a internet. Falta um teste manual com a chave real.

---

## 9. Estrutura do repositório

### Hoje

```
.
├── build.gradle.kts
├── settings.gradle.kts
├── gradlew, gradle/wrapper/
├── README.md
├── docs/DOCUMENTACAO_DO_PROJETO.md
└── src/
    ├── main/kotlin/com/linkscanner/{domain, data/remote, Cli.kt}
    └── test/kotlin/...
```

### Alvo sugerido (quando o app Android for criado)

Um projeto Gradle com dois módulos: o motor continua testável no Codespaces e o app consome o motor.

```
.
├── settings.gradle.kts          include(":engine", ":app")
├── engine/                      (o conteúdo atual, Kotlin puro)
└── app/                         (projeto Android, criado no Android Studio)
```

Correspondência com a estrutura de pastas do documento de requisitos:

| Pasta do documento | Onde está / ficará |
|---|---|
| `domain/` (Validador de URL, Classificador de Risco) | `engine`: `LinkParser`, `StaticLinkAnalyzer`, `UrlClassifier` (pronto) |
| `data/remote/` (SafeBrowsing Service, ApiClient) | `engine`: `SafeBrowsingApi`, `SafeBrowsingThreatSource` (pronto); falta o `ApiClient` (montagem do Retrofit) |
| `data/local/` (AnaliseEntity, AnaliseDao, AppDatabase) | `app` (pendente) |
| `ui/` (Home, Resultado, Histórico, Configurações) | `app` (pendente) |
| `worker/` (ReverificaçãoWorker) | `app` (pendente) |
| `notifications/` | `app` (pendente) |
| `utils/` | conforme necessidade |

Essa reorganização **não deve ser feita agora**, só quando o projeto Android for criado.

---

## 10. Como dividir o trabalho com limitação de hardware

- **Sem Android Studio (Codespaces + terminal):** expansor OkHttp, inspetor de host, timeouts, mapeamento para o Room, testes, cliente da API, documentação.
- **Com Android Studio:** telas XML (Início, Resultado, Histórico, Configurações, Ajuda, LinKiller), emulador, Room/SQLCipher/Keystore, notificações, WorkManager, overlay e AccessibilityService, medições dos RNF.

---

## 11. Próximos passos (em ordem de prioridade)

Preencham a coluna **Responsável** na reunião do grupo.

| # | Tarefa | Requisitos | Depende de | Responsável |
|---|---|---|---|---|
| 1 | Confirmar Kotlin nativo e decidir as inconsistências 7.1 a 7.4 | Todos | - | |
| 2 | Criar a chave do Safe Browsing (Google Cloud: habilitar a API e criar a chave) e guardar em `local.properties` | Mapeamento 6 | - | |
| 3 | `OkHttpUrlExpander` (com testes usando servidor local falso) | RF02 | - | |
| 4 | `HostInspector` real: DNS, TLS, RDAP | RF03 | - | |
| 5 | Tempo-limite global e por etapa | RNF02 | 3 e 4 | |
| 6 | Expor `cacheValidoAte` e criar a conversão para a entidade do Room | RF05 | - | |
| 7 | Criar o projeto Android (módulo `app`) e mover o motor para o módulo `engine` | Mapeamento 1 | 1 | |
| 8 | Telas Início, Resultado, Histórico, Configurações e Ajuda (visual do Figma, com estados Loading/Success/Error) | RF01, RF04, RF05, RF08, RF09 | 7 | |
| 9 | Room + SQLCipher + Keystore (`analises`, `AnaliseDao`) | RF05, banco | 6 e 7 | |
| 10 | Receber links compartilhados (`ACTION_SEND`) | Mapeamento 2 | 8 | |
| 11 | Notificações (canal, permissão `POST_NOTIFICATIONS`) e WorkManager (reanálise com internet) | RF05 (2º), mapeamento 3 e 4 | 9 | |
| 12 | Agente LinKiller: overlay, serviço em primeiro plano, semitransparência | RF06, RNF06 a RNF08 | 8 | |
| 13 | Leitura de links na tela (AccessibilityService) | RF07 | 12 | |
| 14 | Medir RNF01 (RAM), RNF02 (tempo) e RNF06 (FPS) | RNF | 13 | |
| 15 | Preparar a lista de URLs de teste e o roteiro da apresentação | Demonstração | 8 a 13 | |

---

## 12. Plano de demonstração do documento x situação hoje

| Cenário do documento | Dá para mostrar hoje? |
|---|---|
| URL inválida mostra mensagem de validação | Sim, pela CLI e pelos testes (falta a tela) |
| Colar URL válida e ver resultado | Parcial: heurísticas pela CLI; resultado completo depende dos itens 3 e 4 |
| Consulta ao Safe Browsing com indicador de carregamento | Não: faltam a chave (item 2) e a tela |
| Diferença entre "sem ameaça detectada" e "segurança garantida" | Falta o texto na tela. O motor já separa Confiável de "verificação incompleta" |
| Compartilhar do navegador para o Linkscanner | Não: falta o app (item 10) |
| Histórico persiste após fechar o app | Não: falta Room (item 9) |
| Offline sem travar + notificação de teste | Parcial: o motor trata a falha como "verificação incompleta" e não trava; falta a notificação |

Para a parte "Fraude" da demonstração, o documento cita páginas de teste do Safe Browsing.
Procurem a URL exata na documentação da API antes da apresentação e **não** abram links nocivos reais.

---

## 13. Glossário rápido

- **Phishing:** página falsa que imita um site conhecido para roubar dados.
- **Typosquatting:** domínio com erro de digitação proposital (`paypall.com`).
- **Homóglifo:** letra que parece outra (`0` e `o`, `1` e `l`, `а` cirílico e `a` latino).
- **Punycode:** forma ASCII de domínios com acento ou outro alfabeto (`xn--...`).
- **Encurtador:** serviço que esconde o destino real (`bit.ly`).
- **TLS/SSL:** o "cadeado" do HTTPS; o certificado prova quem é o site.
- **RDAP:** consulta pública de dados de registro de domínio (inclui a data de criação).
- **Safe Browsing:** serviço do Google com listas de sites perigosos.
- **Overlay:** janela que aparece por cima de outros aplicativos (a bolinha do LinKiller).
- **Gradle Wrapper:** script `gradlew` que baixa e usa a versão exata do Gradle do projeto.
