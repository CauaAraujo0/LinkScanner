# Interface Figma Make — LinkScanner

Este diretório contém a exportação do Figma Make. Ele foi mantido separado do projeto Kotlin na raiz para evitar conflitos entre as tecnologias.

## Stack exportada

- Next.js 16 / React 19 / TypeScript
- Tailwind CSS 4
- Payload CMS 4 (beta)

## Requisitos

- Node.js >=24.22.1
- pnpm 9, 10 ou 11
- Banco de dados compatível com a configuração Payload e variáveis de ambiente necessárias.

## Executar

```bash
cd figma-frontend
pnpm install
pnpm dev
```

## Observações

- Esta é uma aplicação web separada; ela ainda não foi integrada ao backend Kotlin do LinkScanner.
- O Figma exportou três imagens utilizadas pela interface (`public/linkkiller/agent-base.png`, `agent-dark.png` e `app-agent.png`). Os arquivos de código foram importados nesta branch; esses binários não foram incluídos nesta etapa, portanto a interface pode apresentar imagens ausentes até que sejam adicionados.
- Não foram configuradas credenciais nem banco de dados. Não inclua segredos no repositório.
- A versão exportada usa versões beta do Payload CMS e do pacote de integração Figma.
