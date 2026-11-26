# Levantamento de Requisitos — LinkScanner

**Projeto:** LinkScanner — Detecção de Links Suspeitos e Prevenção de Fraudes  
**Disciplina:** Maturidade em Desenvolvimento de Software  
**Tecnologia:** Kotlin, Android nativo e Kotlin/JVM  
**Grupo:** Lucas Correia, Cauã Castro, Maycon Douglas, Lucas Itaparica, Samuel Feliciano e Eduardo Texeira  
**Revisão:** 26/11/2026  
**Base:** código e documentação presentes na branch `main` do repositório.

> Esta revisão atualiza o levantamento original para refletir a implementação existente. Os requisitos continuam sendo objetivos do projeto. A situação indicada abaixo distingue funcionalidades implementadas, parciais, pendentes e requisitos ainda não validados por medição.

## 1. Visão geral

O LinkScanner busca ajudar usuários a reconhecer links suspeitos, phishing, imitações de domínios legítimos e outros sinais de risco. O repositório contém dois componentes principais:

- **Aplicativo Android (`AndroidApp/`):** aplicativo nativo em Kotlin, com interface XML, Activity principal e serviço de sobreposição.
- **Motor de análise (`BackEnd/`):** aplicação Kotlin/JVM independente, com regras de domínio, verificações de rede, integração com Google Safe Browsing, CLI, testes e demonstração web HTML.

O aplicativo Android e o motor JVM **ainda não estão integrados**. O app possui uma implementação local própria de análise (`UrlAnalyzer`), enquanto o backend possui o fluxo completo coordenado por `UrlClassifier`.

O artefato mobile atual é um projeto Android nativo compilado com Gradle. Não é uma PWA nem o site Next.js/React gerado inicialmente pelo Figma Make. O protótipo visual foi utilizado como referência; o repositório atual contém o app Android e uma demonstração HTML/CSS servida pelo backend.

## 2. Estrutura e configuração do aplicativo Android

O módulo Android é aberto no Android Studio selecionando a pasta `AndroidApp/`.

| Configuração | Valor encontrado |
|---|---|
| Android Gradle Plugin | 8.7.3 |
| Kotlin Android plugin | 2.0.21 |
| compileSdk | 35 |
| minSdk | 23 |
| targetSdk | 35 |
| Java/JVM target | 17 |
| applicationId / namespace | `com.linkscanner.android` |
| versionCode / versionName | 3 / 0.3.0 |

A interface é definida em `app/src/main/res/layout/activity_main.xml` e controlada principalmente por `MainActivity.kt`. A navegação alterna seções da mesma Activity. Não foram encontrados Fragments, ViewModels ou Jetpack Compose.

### 2.1 Telas e funcionalidades

| Área | Comportamento encontrado |
|---|---|
| Scanner | Campo de URL, botão Analisar, status, pontuação, domínio, motivos e detalhes técnicos. |
| Histórico | Exibe até 10 análises salvas localmente. |
| Alertas | Filtra do histórico as entradas Suspeito ou Fraude. |
| Configurações | Alterna verificações locais, recebimento pelo agente, notificações, tema escuro e atalho flutuante. |
| Central de ajuda | Orientações estáticas em uma caixa de diálogo. |

### 2.2 Análise implementada no app Android

O `UrlAnalyzer`, definido em `MainActivity.kt`, executa em uma thread de trabalho por meio de um Executor e devolve o resultado à interface. Essa lógica é independente do `UrlClassifier` de `BackEnd/`.

A implementação Android:

- valida entradas HTTP/HTTPS, acrescenta `https://` quando não há protocolo e limita a URL a 2.048 caracteres;
- aplica heurísticas para HTTP, credenciais na URL, Punycode, endereço IP, excesso de subdomínios, encurtadores, portas incomuns e termos associados a páginas de autenticação;
- tenta seguir até cinco redirecionamentos por requisições HEAD, com timeouts de conexão/leitura de 1.500 ms por requisição; interrompe o seguimento se o próximo destino usar HTTP;
- quando as verificações de rede estão habilitadas, consulta DNS, tenta validar TLS em URLs HTTPS e consulta a idade do domínio por RDAP;
- **não consulta Google Safe Browsing**. A própria interface informa que a reputação não está conectada nesta versão.

A classificação no app Android é:

| Resultado | Regra |
|---|---|
| Fraude | Pontuação igual ou superior a 70. |
| Suspeito | Pontuação igual ou superior a 25 e inferior a 70. |
| Sem sinais locais — análise incompleta | Pontuação abaixo de 25. |

Portanto, o aplicativo Android atual **não declara um endereço como Confiável**. Ausência de indicadores locais não equivale a uma consulta limpa de reputação nem a uma garantia de segurança.

### 2.3 Recursos Android

- **Compartilhamento:** o manifesto recebe `Intent.ACTION_SEND` com MIME `text/plain`; a Activity tenta extrair uma URL do texto recebido. É uma ação explícita do usuário.
- **Notificações:** usa `NotificationChannel`, `NotificationManager` e solicita `POST_NOTIFICATIONS` no Android 13 ou superior. A notificação é emitida após análise quando a opção está habilitada.
- **Atalho flutuante LinKiller:** `FloatingAgentService` usa `WindowManager`, `TYPE_APPLICATION_OVERLAY` e serviço em primeiro plano. A bolha pode ser movida e expandida para mostrar atalhos.
- **Preferências:** `SharedPreferences` armazena opções, tema e histórico.

O LinKiller **não monitora continuamente outros aplicativos nem lê automaticamente o conteúdo da tela**. Não foi encontrado `AccessibilityService`; a recepção de links acontece pelo compartilhamento explícito.

## 3. Motor de análise Kotlin/JVM

A pasta `BackEnd/` contém um motor separado. Seu ponto central é `UrlClassifier`, que coordena interpretação da URL, heurísticas estáticas, expansão de redirecionamentos, sinais técnicos e consulta de reputação.

| Componente | Responsabilidade |
|---|---|
| `domain/LinkParser.kt` | Normaliza e valida URLs HTTP/HTTPS. |
| `domain/StaticLinkAnalyzer.kt` | Aplica heurísticas estáticas e gera motivos de risco. |
| `domain/BrandCatalog.kt` e `Similarity.kt` | Detectam domínios semelhantes a marcas conhecidas. |
| `domain/UrlClassifier.kt` | Coordena verificações e determina a classificação final. |
| `data/net/RedirectExpander.kt` | Expande redirecionamentos. |
| `data/net/DefaultHostInspector.kt`, `HostChecks.kt` e `RdapClient.kt` | Coletam sinais DNS, TLS e idade do domínio. |
| `data/remote/SafeBrowsingApi.kt` e `SafeBrowsingThreatSource.kt` | Implementam a consulta ao Google Safe Browsing v5. |
| `data/LinkscannerFactory.kt` | Monta o motor com OkHttp, Retrofit, DNS, TLS, RDAP e Safe Browsing. |

O backend usa três classificações:

- **Fraude:** existe motivo que confirma fraude ou pontuação igual/superior a 70.
- **Suspeito:** pontuação igual/superior a 25 ou verificação necessária incompleta.
- **Confiável:** pontuação inferior a 25, reputação consultada, HTTPS, TLS válido e DNS resolvido.

Os timeouts padrão do motor JVM são 900 ms para expansão e 1.000 ms para sinais técnicos e reputação, que rodam em paralelo. O pior caso projetado é 1,9 segundo. Isso é uma configuração do código, não uma medição real de desempenho.

### 3.1 Google Safe Browsing e demonstração web

A integração Google Safe Browsing v5 pelo método `urls.search` existe no backend JVM. A chave é recebida por configuração; na CLI, pela variável de ambiente `SAFE_BROWSING_API_KEY`. O AndroidApp não chama essa API nem utiliza o `UrlClassifier`.

O repositório também possui uma demonstração HTML/CSS servida pelo backend (`WebDemo.kt`). Ela é distinta do aplicativo Android e do protótipo Next.js/React do Figma.

## 4. Requisitos funcionais — rastreabilidade

Legenda: **Implementado no app** = comportamento correspondente encontrado no código Android; **Parcial** = existe parte do fluxo, mas não o requisito completo; **Pendente** = não encontrado na implementação atual.

| ID | Requisito | Situação | Evidência / observação |
|---|---|---|---|
| RF01 | Submissão de URL | Implementado no app | Campo, colagem manual, validação e botão Analisar. |
| RF02 | Extração e expansão de links encurtados | Parcial | Extração de texto compartilhado e até cinco redirecionamentos via HEAD; cobertura limitada. |
| RF03 | Classificação Confiável/Suspeito/Fraude | Parcial | App classifica Fraude/Suspeito/Inconclusivo; não consulta Safe Browsing nem emite Confiável. Backend tem as três classes, mas é separado. |
| RF04 | Diagnóstico detalhado | Implementado localmente | Mostra pontuação, domínio, motivos e detalhes DNS/TLS/RDAP/redirecionamentos; reputação não consultada. |
| RF05 | Histórico de verificações | Parcial | Até 10 entradas em SharedPreferences; sem Room, login ou estrutura de banco especificada. |

### 4.1 Mapeamento técnico acadêmico

| Item | Situação | Observação |
|---|---|---|
| Arquitetura mobile | Parcial | Uma Activity principal e layout XML; sem Fragments/ViewModels. |
| Listeners e eventos | Implementado em parte | `setOnClickListener`, `EditText` e `Intent.ACTION_SEND`. |
| Notificações | Implementado em parte | Canal, permissão e alerta após análise. |
| Operações em segundo plano | Parcial | Executor para análise fora da UI e serviço em primeiro plano para overlay; sem WorkManager. |
| Comunicação via rede | Parcial | App usa HTTP/HTTPS, DNS, TLS e RDAP; Safe Browsing só no backend. |
| Webservice/API | Parcial | Safe Browsing implementado no backend, não integrado ao app. |
| Carregamento assíncrono | Parcial | Thread de trabalho e texto “Analisando...”; sem ProgressBar/estados completos. |
| Persistência | Parcial | SharedPreferences; sem Room/SQLite. |

## 5. Requisitos não funcionais

| ID | Requisito | Situação atual |
|---|---|---|
| RNF01 | RAM inferior a 50 MB e baixo consumo | Não validado; sem medições de memória/bateria. |
| RNF02 | Resposta em até 2 s em 4G | Não validado no Android. Timeouts individuais de 1.500–1.800 ms podem ocorrer em etapas sequenciais. Backend tem timeouts projetados de 1,9 s, mas não está integrado. |
| RNF03 | Uptime de backend >= 99,9% | Pendente; não foi identificada implantação monitorada. |
| RNF04 | HTTPS/TLS 1.3 em todo o tráfego | Parcial; algumas conexões usam HTTPS, sem comprovação global de TLS 1.3. |
| RNF05 | Histórico global somente com hashes SHA-256 | Não atendido: o app armazena strings com URL/host em SharedPreferences local. |
| RNF06 | Overlay >= 40 FPS e sem obstruir controles | Não validado; sem medição de FPS. |
| RNF07 | Overlay só sob evento/sem GPU em repouso | Não validado; sem medição de GPU/bateria. |
| RNF08 | Ícone semitransparente ocioso e sem bloquear toques | Parcial/não conforme: alpha 0,38 quando expandido e 1,0 recolhido; sem teste abrangente. |

### 5.1 Privacidade e persistência

O manifesto declara `allowBackup=true`. O histórico e as preferências são armazenados em SharedPreferences. Não foram encontrados Room, `AnaliseEntity`, `AnaliseDao`, SQLCipher AES-256 ou uso do Android Keystore para proteger a chave do banco. A exigência de armazenamento criptografado e somente hashes ainda não foi atendida.

### 5.2 Segundo plano e sobreposição

`FloatingAgentService` é um serviço em primeiro plano do tipo `specialUse` e usa a permissão `SYSTEM_ALERT_WINDOW`. A bolha pode ser movida e expandida para mostrar atalhos. Não foram encontrados WorkManager ou AccessibilityService. O app recebe links compartilhados por ação explícita do usuário, sem monitoramento contínuo.

## 6. Banco de dados, API e execução

| Elemento | Requisito original | Implementação atual |
|---|---|---|
| Histórico | Tabela local `analises` com URL original/final, status, motivos, fonte e timestamps. | Até 10 entradas textuais em SharedPreferences. |
| Acesso a dados | Room, AnaliseEntity e AnaliseDao. | Não encontrado. |
| Criptografia | SQLCipher AES-256. | Não encontrado. |
| Chaves | Android Keystore. | Não encontrado para o histórico. |
| Identidade | Histórico de usuários autenticados. | Não há autenticação/login no app. |

O grupo precisa decidir se o histórico será local e sem login ou associado a contas. A decisão deve ser compatível com a exigência de não associar URLs a identidades pessoais.

### 6.1 Abrir e executar o app

1. Abra o Android Studio e escolha **Open**.
2. Selecione a pasta `AndroidApp/` (não a pasta `BackEnd/`).
3. Aguarde a sincronização do Gradle. O projeto declara JDK 17 e Android SDK 35.
4. Execute a configuração `app` em um emulador ou dispositivo Android conectado.
5. Alternativamente, o workflow `.github/workflows/android-build.yml` compila o APK debug e publica o artefato da execução do GitHub Actions.

A compilação bem-sucedida não comprova desempenho, privacidade, precisão ou integração; esses pontos precisam de testes específicos.

## 7. Plano de demonstração prática

### 7.1 Cenários já disponíveis no código

| Cenário | Situação |
|---|---|
| Navegar entre Scanner, Histórico, Alertas e Configurações. | Implementado no código; confirmar em aparelho. |
| Inserir URL válida/inválida e visualizar validação. | Implementado. |
| Ver pontuação, status, motivos, DNS/TLS e idade do domínio. | Implementado com análise local e rede; depende de conectividade. |
| Fechar/reabrir e conferir histórico. | SharedPreferences implementado; confirmar em dispositivo. |
| Compartilhar texto/link de outro app. | Filtro ACTION_SEND presente; testar em navegador e outros apps. |
| Receber notificação após análise. | Implementado; exige permissão e opção habilitada. |
| Ativar, mover e expandir a bolha flutuante. | Implementado; exige permissão de sobreposição. |

### 7.2 Cenários ainda não demonstráveis como requisitos completos

- Consulta real do aplicativo Android ao Google Safe Browsing.
- Classificação Confiável baseada em reputação consultada, DNS resolvido e TLS válido.
- Histórico estruturado com Room, SQLCipher e chave protegida pelo Android Keystore.
- Reanálise agendada por WorkManager.
- Leitura automática de links exibidos em outros aplicativos por AccessibilityService.
- Medições de RAM, bateria, tempo de resposta, FPS do overlay e compatibilidade entre dispositivos.
- Backend implantado com monitoramento de disponibilidade, autenticação ou histórico global.

## 8. Próximos passos recomendados

1. Integrar AndroidApp ao motor Kotlin/JVM ou extrair o domínio comum para uma biblioteca compatível com Android, evitando regras duplicadas.
2. Definir a arquitetura de integração com Safe Browsing sem expor a chave no APK.
3. Implementar Room e decidir a política do histórico; avaliar SQLCipher/Keystore conforme o requisito.
4. Testar compartilhamento, notificações e preferências em dispositivos reais.
5. Decidir formalmente o escopo do LinKiller e avaliar privacidade e limites do Android antes de qualquer monitoramento de tela.
6. Medir os requisitos não funcionais e documentar resultados.

> **Limite importante:** a análise Android identifica indícios, mas não consulta todas as fontes previstas. “Sem sinais locais — análise incompleta” não significa que o endereço seja confiável. HTTPS, DNS resolvido ou certificado válido isoladamente também não garantem legitimidade. A interface deve comunicar quais verificações foram realizadas e quais ficaram indisponíveis.

## 9. Arquivos consultados

Repositório `CauaAraujo0/LinkScanner`, branch `main`. Principais arquivos examinados:

- `README.md`
- `AndroidApp/README.md`
- `AndroidApp/app/build.gradle.kts`
- `AndroidApp/app/src/main/AndroidManifest.xml`
- `AndroidApp/app/src/main/java/com/linkscanner/android/MainActivity.kt`
- `AndroidApp/app/src/main/java/com/linkscanner/android/FloatingAgentService.kt`
- `AndroidApp/app/src/main/res/layout/activity_main.xml`
- `BackEnd/src/main/kotlin/com/linkscanner/domain/UrlClassifier.kt`
- `BackEnd/src/main/kotlin/com/linkscanner/data/LinkscannerFactory.kt`
- `docs/DOCUMENTACAO_DO_PROJETO.md`

_Revisão elaborada em 26/11/2026 com base nos arquivos presentes no repositório. Requisitos não comprovados por código, teste ou medição foram mantidos como parciais, pendentes ou não validados._
