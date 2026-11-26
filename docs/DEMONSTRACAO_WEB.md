# Demonstração web local

A demonstração web é uma interface HTML simples servida pelo próprio backend Kotlin. Ela reutiliza o motor de análise existente (`LinkscannerFactory` e `UrlClassifier`) e não utiliza JavaScript, TypeScript, React ou Payload CMS.

## Requisitos

- JDK 21.
- Acesso à internet para as verificações de DNS, TLS, redirecionamentos, RDAP e Google Safe Browsing.
- Uma chave do Google Safe Browsing é opcional. Sem ela, a consulta de reputação fica indisponível e o motor não classifica o link como Confiável.

## Executar no GitHub Codespaces

Abra o terminal e entre na pasta do backend:

```bash
cd /workspaces/LinkScanner/BackEnd
```

Ative o Java 21. Nos Codespaces em que `/home/codespace/java/current` continua apontando para o Java 25, use também a atualização explícita do PATH:

```bash
export JAVA_HOME=/usr/local/sdkman/candidates/java/21.0.13.0+2-ms
export PATH="$JAVA_HOME/bin:$PATH"
java -version
```

Confirme que a versão exibida é Java 21. Depois, execute os testes:

```bash
./gradlew cleanTest test
```

Inicie a demonstração:

```bash
./gradlew runWeb
```

A aplicação informa no terminal o endereço local, por padrão:

```text
http://127.0.0.1:8080
```

No Codespaces, abra a aba **Ports** (Portas), encaminhe a porta `8080` se ela não aparecer automaticamente e abra o endereço disponibilizado pelo Codespaces. Mantenha a visibilidade da porta como **Private**. O servidor continua escutando apenas em `127.0.0.1` dentro do ambiente.\n\nSe a porta 8080 já estiver ocupada, escolha outra porta:

```bash
LINKSCANNER_WEB_PORT=8081 ./gradlew runWeb
```

Nesse caso, encaminhe a porta `8081` na aba **Ports** e abra o endereço privado disponibilizado pelo Codespaces.

Para habilitar a consulta do Google Safe Browsing, defina a variável de ambiente antes de iniciar o servidor:

```bash
export SAFE_BROWSING_API_KEY="SUA_CHAVE"
./gradlew runWeb
```

Não coloque a chave diretamente no código, no HTML ou em arquivos versionados. Não compartilhe o valor da chave em capturas de tela ou mensagens.

Para encerrar o servidor, volte ao terminal e pressione `Ctrl+C`.

## O que a página apresenta

- Campo para inserir uma URL e botão para iniciar a análise.
- Classificação Confiável, Suspeito ou Fraude.
- Pontuação e nível de risco.
- Domínio, URL original e destino final.
- Quantidade e cadeia de redirecionamentos.
- Resultado das verificações DNS, TLS e Google Safe Browsing.
- Motivos que contribuíram para a classificação.

A interface mostra o resultado retornado pelo motor Kotlin; ela não implementa uma segunda versão das regras de segurança.

## Segurança e limitações

- O servidor escuta somente em `127.0.0.1`, por padrão na porta 8080. Não o altere para `0.0.0.0` nem o publique na internet.
- O formulário usa um token aleatório por execução para dificultar submissões cross-site.
- O corpo da requisição e o tamanho da URL têm limites.
- Os valores dinâmicos são escapados antes de serem inseridos no HTML.
- A interface envia somente formulários HTML tradicionais; não há código JavaScript ou TypeScript.
- Esta demonstração acadêmica não é um serviço público de análise. Uma implantação pública exigiria proteções adicionais contra SSRF, abuso, varredura de rede, DNS rebinding, autenticação e limitação de requisições.
- Uma classificação Confiável não é garantia absoluta de segurança. A reputação e o conteúdo de um site podem mudar depois da análise.

O aplicativo Android continua sendo uma etapa separada do projeto.
