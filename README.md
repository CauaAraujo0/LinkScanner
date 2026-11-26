# LinkScanner

O **LinkScanner** é um projeto de segurança voltado à análise de URLs. Seu objetivo é identificar características associadas a links maliciosos, tentativas de phishing e imitações de domínios legítimos, apresentando uma classificação acompanhada dos motivos que levaram ao resultado.

O projeto está organizado em três partes:

- **Motor de análise (`BackEnd/`):** Kotlin/JVM, responsável pelo processamento e classificação das URLs, incluindo a integração com Google Safe Browsing v5.
- **Aplicativo Android (`AndroidApp/`):** aplicativo nativo em Kotlin, com scanner local, histórico, notificações, compartilhamento e atalho flutuante.
- **Demonstração web:** interface HTML/CSS servida pelo backend Kotlin.

> **Estado atual:** o projeto Android possui uma primeira implementação funcional, mas ainda utiliza um analisador local próprio. O motor Kotlin/JVM e sua integração com Google Safe Browsing permanecem separados e ainda não estão integrados ao aplicativo Android. A versão Android não classifica URLs como Confiáveis enquanto a reputação não for consultada.

---

## Documentação

| Documento | Descrição |
|---|---|
| [Levantamento de requisitos atualizado](docs/LEVANTAMENTO_DE_REQUISITOS_ATUALIZADO.md) | Requisitos, estado real do app Android, backend, limitações e próximos passos. |
| [Funcionamento do aplicativo](docs/FUNCIONAMENTO_DO_APP.md) | Objetivo, fluxo esperado e critérios de classificação do motor. |
| [Android – instalação e limitações](AndroidApp/README.md) | Como abrir o projeto no Android Studio e o que a versão inicial já faz. |
| [Backend](docs/BACKEND.md) | Arquitetura Kotlin/JVM, processamento de URLs, integrações e testes. |
| [Demonstração web](docs/DEMONSTRACAO_WEB.md) | Instruções para executar a interface HTML local. |
| [Documentação do projeto](docs/DOCUMENTACAO_DO_PROJETO.md) | Visão consolidada da arquitetura, estado atual e decisões pendentes. |

## Tecnologias

**Android:** Kotlin, Android Gradle Plugin, Activity, layouts XML, NotificationManager, WindowManager e serviço em primeiro plano.

**Motor:** Kotlin/JVM, Gradle, Coroutines, Retrofit, OkHttp, Google Safe Browsing v5 e JUnit.

**Demonstração web:** Kotlin, JDK HttpServer, HTML e CSS.

## Estrutura

```text
LinkScanner/
├── AndroidApp/       # Projeto Android Studio independente
├── BackEnd/          # Motor Kotlin/JVM, testes, CLI e demonstração web
├── design/           # Referências visuais e paleta
├── docs/             # Documentação do projeto
└── README.md
```

## Segurança

- Não versione chaves de API, tokens, senhas ou outras credenciais.
- O app Android ainda não consulta Google Safe Browsing.
- Um resultado sem indicadores locais **não significa que o endereço seja seguro**.
- O app Android ainda não está integrado ao motor Kotlin/JVM; consulte o levantamento atualizado para conhecer as diferenças e limitações.

---

**LinkScanner — análise de links e identificação de ameaças.**
