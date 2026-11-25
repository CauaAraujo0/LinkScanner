# LinkScanner

O **LinkScanner** é um projeto de segurança voltado à análise de URLs. Seu objetivo é identificar características associadas a links maliciosos, tentativas de phishing e imitações de domínios legítimos, apresentando uma classificação acompanhada dos motivos que levaram ao resultado.

O projeto é dividido em duas partes principais:

- **Frontend:** interface web responsável pela interação com o usuário.
- **Backend:** motor de análise desenvolvido em Kotlin/JVM, responsável pelo processamento e classificação das URLs.

> **Estado atual:** o frontend e o backend estão presentes no repositório, mas ainda não estão integrados. A análise completa pela interface web é uma etapa futura do projeto.

---

## Documentação

| Documento | Descrição |
|---|---|
| [Funcionamento do aplicativo](docs/FUNCIONAMENTO_DO_APP.md) | Apresenta o objetivo, o fluxo esperado de utilização, os critérios de classificação e os resultados da análise. |
| [Frontend](docs/FRONTEND.md) | Explica as tecnologias, a organização e a execução da interface web. |
| [Backend](docs/BACKEND.md) | Documenta a arquitetura Kotlin, o processamento das URLs, as heurísticas, as integrações e os testes. |

## Tecnologias utilizadas

**Frontend**
- Next.js
- React
- TypeScript
- Tailwind CSS
- Payload CMS

**Backend**
- Kotlin/JVM
- Gradle
- Retrofit
- Google Safe Browsing
- JUnit

Consulte as documentações específicas para conhecer os requisitos e procedimentos de execução de cada parte.

## Estrutura do repositório

```text
LinkScanner/
├── README.md
├── docs/
│   ├── FUNCIONAMENTO_DO_APP.md
│   ├── FRONTEND.md
│   └── BACKEND.md
├── figma-frontend/
│   └── Aplicação web
└── BackEnd/
    └── Motor de análise Kotlin/JVM
```

A organização interna de cada módulo está descrita em sua respectiva documentação.

## Status do projeto

O LinkScanner encontra-se em desenvolvimento. A interface web e o motor de análise estão sendo desenvolvidos separadamente, com integração entre as duas partes prevista para uma etapa posterior.

## Segurança

- Não versione chaves de API, tokens, senhas ou outras credenciais.
- Utilize variáveis de ambiente ou arquivos locais ignorados pelo Git para armazenar informações sensíveis.
- Não exponha credenciais de serviços externos no código executado pelo navegador.

---

**LinkScanner — análise de links e identificação de ameaças.**
