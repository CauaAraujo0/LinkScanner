# Frontend

## 1. Visão geral

O frontend do LinkScanner é a camada de interface com a qual o usuário deverá interagir para informar links e consultar os resultados das análises.

A versão presente no repositório foi exportada do **Figma Make** e está separada do motor Kotlin/JVM. Essa separação evita misturar as dependências e os processos de execução das duas aplicações.

> **Atenção:** o frontend web ainda não está integrado ao backend Kotlin. A interface exportada não deve ser considerada uma aplicação completa de análise de links até que a comunicação entre as duas partes seja implementada e testada.

## 2. Tecnologias

As tecnologias e versões efetivamente utilizadas devem ser consultadas no arquivo `package.json` do frontend. A configuração exportada utiliza:

- **Next.js:** framework da aplicação web.
- **React:** construção da interface por componentes.
- **TypeScript:** tipagem estática do código.
- **Tailwind CSS:** estilização da interface.
- **Payload CMS:** camada de gerenciamento de conteúdo presente na configuração exportada.
- **pnpm:** gerenciador de pacotes.

## 3. Estrutura

O código da interface está localizado em `figma-frontend/`.

A organização interna deve ser consultada diretamente nessa pasta. Como o projeto foi exportado do Figma Make e pode sofrer alterações durante a implementação, evite tratar nomes de componentes ou diretórios como uma arquitetura definitiva sem verificar o código atual.

## 4. Requisitos e execução

Consulte o campo `engines` e os scripts do arquivo `package.json` para confirmar a versão exigida do Node.js e os comandos disponíveis.

Em uma instalação padrão com pnpm, a execução de desenvolvimento é feita a partir da pasta do frontend:

```bash
cd figma-frontend
pnpm install
pnpm dev
```

Para consultar os demais comandos disponíveis:

```bash
pnpm run
```

## 5. Integração com o backend

A integração com o motor Kotlin ainda precisa ser implementada. Essa etapa deverá definir, entre outros pontos:

- O contrato da API que receberá a URL.
- O formato da resposta com status, pontuação, motivos e informações de verificação.
- O tratamento de entradas inválidas, falhas de rede e verificações indisponíveis.
- A forma segura de manter credenciais de serviços externos no lado do servidor.

A chave do Google Safe Browsing não deve ser incluída no código do navegador ou em variáveis públicas do frontend.

## 6. Observações

- A configuração exportada pode depender de variáveis de ambiente e de serviços adicionais.
- Verifique as dependências e os scripts do `package.json` antes de atualizar as instruções de execução.
- A interface e o backend devem ser executados e validados separadamente até que a integração esteja concluída.

Consulte também:
- [Funcionamento esperado do aplicativo](FUNCIONAMENTO_DO_APP.md)
- [Backend](BACKEND.md)
