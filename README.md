# LinkScanner

O **LinkScanner** é um projeto de segurança voltado à análise de URLs. Seu objetivo é identificar características associadas a links maliciosos, tentativas de phishing e imitações de domínios legítimos, apresentando uma classificação acompanhada dos motivos que levaram ao resultado.

O projeto é dividido em três partes:

- **Motor de análise (`BackEnd/`):** Kotlin/JVM, responsável pelo processamento e classificação das URLs. Já existe e possui testes automatizados.
- **Aplicativo Android (Kotlin):** parte principal do projeto, conforme o levantamento de requisitos. Ainda será criado e reaproveitará o motor.
- **Demonstração web (Kotlin):** versão simples, apenas para apresentação rápida. O grupo decidiu **não** usar Payload CMS nem arquivos JavaScript/TypeScript.

> **Estado atual:** o motor de análise possui testes automatizados. A demonstração web em HTML/Kotlin foi implementada e precisa ser validada no Codespaces. O aplicativo Android ainda será criado.

---

## Documentação

| Documento | Descrição |
|---|---|
| [Funcionamento do aplicativo](docs/FUNCIONAMENTO_DO_APP.md) | Apresenta o objetivo, o fluxo esperado de utilização, os critérios de classificação e os resultados da análise. |
| [Backend](docs/BACKEND.md) | Documenta a arquitetura Kotlin, o processamento das URLs, as heurísticas, as integrações e os testes. |
| [Demonstração web](docs/DEMONSTRACAO_WEB.md) | Instruções para executar a interface HTML local servida pelo backend Kotlin. |
| [Documentação do projeto](docs/DOCUMENTACAO_DO_PROJETO.md) | Decisões do grupo, rastreabilidade com os requisitos, lacunas conhecidas e próximos passos. |

## Tecnologias utilizadas

**Motor de análise**
- Kotlin/JVM
- Gradle
- Kotlin Coroutines
- Retrofit e OkHttp
- Google Safe Browsing API v5
- JDK HttpServer (servidor local da demonstração web)
- HTML/CSS (interface sem JavaScript/TypeScript)
- JUnit

**Aplicativo Android (planejado)**
- Kotlin, Android Studio, Activity, Fragment e ViewModel
- Room (SQLite), WorkManager e notificações do Android

Consulte as documentações específicas para conhecer os requisitos e procedimentos de execução de cada parte.

## Estrutura do repositório

```text
LinkScanner/
├── README.md
├── docs/
│   ├── FUNCIONAMENTO_DO_APP.md
│   ├── BACKEND.md
│   ├── DEMONSTRACAO_WEB.md
│   └── DOCUMENTACAO_DO_PROJETO.md
├── design/
│   ├── PALETA.md
│   ├── telas/               capturas do protótipo (referência visual)
│   └── linkkiller/          imagens do mascote
└── BackEnd/
    └── Motor de análise Kotlin/JVM
```

A organização interna de cada módulo está descrita em sua respectiva documentação.

## Status do projeto

O LinkScanner encontra-se em desenvolvimento. O motor de análise possui testes automatizados; a demonstração web foi adicionada e aguarda validação de execução no Codespaces. O aplicativo Android permanece pendente. O protótipo visual feito no Figma Make serve apenas como referência de design (pasta `design/`).

## Segurança

- Não versione chaves de API, tokens, senhas ou outras credenciais.
- Utilize variáveis de ambiente ou arquivos locais ignorados pelo Git para armazenar informações sensíveis.
- Não exponha credenciais de serviços externos em código distribuído ao usuário (por exemplo, HTML ou páginas web).

---

**LinkScanner — análise de links e identificação de ameaças.**