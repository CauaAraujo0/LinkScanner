# LinkScanner

O **LinkScanner** é um projeto de segurança voltado à análise de URLs. Seu objetivo é identificar características associadas a links maliciosos, tentativas de phishing e imitações de domínios legítimos, apresentando uma classificação acompanhada dos motivos que levaram ao resultado.

O projeto está organizado em três partes:

- **Motor de análise (\`BackEnd/\`):** Kotlin/JVM, responsável pelo processamento e classificação das URLs.
- **Aplicativo Android (\`AndroidApp/\`):** aplicativo nativo em Kotlin, aberto no Android Studio como projeto independente.
- **Demonstração web:** interface HTML/CSS servida pelo backend Kotlin, sem JavaScript/TypeScript.

> **Estado atual:** a primeira estrutura do aplicativo Android foi adicionada. A versão 0.1.0 oferece análise heurística local e histórico. As verificações remotas de reputação, DNS, TLS e redirecionamentos ainda não estão integradas ao app.

---

## Documentação

| Documento | Descrição |
|---|---|
| [Funcionamento do aplicativo](docs/FUNCIONAMENTO_DO_APP.md) | Objetivo, fluxo esperado, critérios de classificação e resultados. |
| [Android – instalação e limitações](AndroidApp/README.md) | Como abrir o projeto no Android Studio e o que a versão inicial já faz. |
| [Backend](docs/BACKEND.md) | Arquitetura Kotlin, processamento das URLs, heurísticas, integrações e testes. |
| [Demonstração web](docs/DEMONSTRACAO_WEB.md) | Instruções para executar a interface HTML local. |
| [Documentação do projeto](docs/DOCUMENTACAO_DO_PROJETO.md) | Decisões, requisitos, lacunas e próximos passos. |

## Tecnologias

**Motor:** Kotlin/JVM, Gradle, Coroutines, Retrofit, OkHttp e JUnit.

**Android:** Kotlin, Android Gradle Plugin, Activity e layouts XML.

**Demonstração web:** Kotlin, JDK HttpServer, HTML e CSS.

## Estrutura

\`\`\`text
LinkScanner/
├── AndroidApp/       # Projeto Android Studio independente
├── BackEnd/          # Motor Kotlin/JVM e demonstração web
├── design/           # Referências visuais e paleta
├── docs/             # Documentação do projeto
└── README.md
\`\`\`

## Segurança

- Não versione chaves de API, tokens, senhas ou outras credenciais.
- A versão Android inicial não inclui chave do Google Safe Browsing.
- Um resultado sem indicadores locais **não significa que o endereço é seguro**. Até a integração das verificações remotas, o aplicativo informa que a análise está incompleta.

---

**LinkScanner — análise de links e identificação de ameaças.**
