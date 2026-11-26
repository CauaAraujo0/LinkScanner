# Backend

## 1. Visão geral

O backend do LinkScanner contém o motor responsável por analisar URLs e produzir um resultado estruturado de segurança.

Ele foi desenvolvido em **Kotlin/JVM**, sem dependência do Android. Isso permite executar e testar a lógica na JVM e reaproveitá-la futuramente em outras camadas da aplicação.

O ponto central do processamento é a classe `UrlClassifier`, que coordena a interpretação da URL, as heurísticas estáticas, a expansão de redirecionamentos, as verificações técnicas e a consulta à base de reputação.

## 2. Tecnologias

- **Kotlin/JVM:** linguagem e ambiente de execução do motor.
- **Gradle:** build e gerenciamento das tarefas (Gradle 8.11.1 fixado pelo Wrapper).
- **Kotlin Coroutines:** execução paralela das verificações e tempos-limite.
- **Retrofit:** comunicação HTTP com o serviço de reputação.
- **OkHttp:** expansão de redirecionamentos, consulta RDAP e base do Retrofit.
- **Google Safe Browsing v5:** consulta a endereços associados a ameaças conhecidas.
- **JUnit:** testes automatizados.

A configuração e as versões exatas estão no arquivo `build.gradle.kts`.

**Requisito de ambiente:** Java 17 a 23 (recomendado: 21). O Gradle 8.11.1 não funciona com Java 24 ou superior. Os Codespaces atuais vêm com Java 25; nesse caso, instale e ative o Java 21 com o SDKMAN:

```bash
sdk list java | grep -E ' 21\.'      # procure o identificador exato, por exemplo 21.0.9-tem
sdk install java <identificador>
sdk use java <identificador>
java -version                        # deve mostrar 21
```

## 3. Organização em camadas

O código é organizado principalmente em três grupos:

### `domain`

Contém as regras e os modelos centrais da análise, sem depender diretamente dos serviços externos.

| Componente | Responsabilidade |
|---|---|
| `LinkParser` | Interpreta, normaliza e valida a URL recebida. |
| `StaticLinkAnalyzer` | Aplica heurísticas que podem ser avaliadas sem chamadas de rede. |
| `BrandCatalog` | Mantém referências a marcas e domínios oficiais usados na detecção de imitações. |
| `Similarity` | Apoia a comparação de nomes e a identificação de variações semelhantes. |
| `UrlClassifier` | Coordena as etapas e determina a classificação final. |
| `Models` | Define os modelos de resultado, status, motivos e informações de verificação. |
| `Ports` | Define contratos para expansão de URLs, inspeção de hosts e consulta de ameaças. |

### `data/remote`

Contém a comunicação com serviços externos.

| Componente | Responsabilidade |
|---|---|
| `SafeBrowsingApi` | Define a comunicação com a API do Google Safe Browsing. |
| `SafeBrowsingThreatSource` | Implementa a consulta de reputação e interpreta as respostas. |

### `data/net`

Contém as implementações concretas das verificações de rede, que respeitam os contratos definidos em `Ports`.

| Componente | Responsabilidade |
|---|---|
| `HttpTransport` / `OkHttpHttpTransport` | Camada de acesso HTTP (via OkHttp), isolada para facilitar os testes. |
| `RedirectExpander` | Segue encurtadores e redirecionamentos para encontrar o destino final (RF02). |
| `DefaultHostInspector` | Reúne os sinais do host: resolução DNS, validade do certificado TLS e idade do domínio. |
| `HostChecks` | Resolução de DNS e sonda TLS usando recursos do JDK. |
| `RdapClient` | Consulta a data de registro do domínio via RDAP. |

### `data`

`LinkscannerFactory` monta o `UrlClassifier` completo com as implementações reais (OkHttp, DNS e TLS do JDK, RDAP e Safe Browsing via Retrofit).

### Tempos-limite (RNF02)

A classe `Timeouts` define os prazos de cada etapa: 900 ms para a expansão e 1000 ms para os sinais de rede e para a reputação (que rodam juntos). O pior caso padrão é de 1,9 s. O que estourar o prazo vira "verificação incompleta" e resulta em `SUSPICIOUS`; a análise nunca fica travada.

## 4. Fluxo de análise

De forma simplificada, o `UrlClassifier` executa as seguintes etapas:

1. **Interpretação:** recebe a entrada e tenta convertê-la em uma URL válida.
2. **Análise estática inicial:** procura sinais suspeitos no endereço original.
3. **Expansão:** tenta seguir encurtadores e redirecionamentos para identificar o destino final.
4. **Análise do destino:** aplica novamente as heurísticas ao endereço final, quando ele for diferente do original.
5. **Verificações técnicas:** consulta sinais do host, como resolução DNS e validade TLS.
6. **Consulta de reputação:** verifica as URLs na fonte de ameaças configurada.
7. **Pontuação e classificação:** reúne os motivos, calcula a pontuação e determina o status.
8. **Resultado:** retorna um `ScanResult` com URLs, classificação, motivos, cadeia de redirecionamentos e informações das verificações.

## 5. Heurísticas estáticas

A `StaticLinkAnalyzer` verifica características do endereço que não exigem consulta à rede, como:

- Ausência de HTTPS.
- Uso de endereço IP como host.
- Uso de encurtadores conhecidos.
- Terminações de domínio consideradas arriscadas pela lista interna.
- Excesso de subdomínios.
- Termos associados a iscas ou mensagens de urgência.
- Caracteres Unicode, Punycode e mistura de alfabetos.
- Imitação de marcas (*lookalike* e *typosquatting*).

Cada sinal pode gerar um `SecurityReason`, que contém um código, uma mensagem, uma severidade e uma pontuação.

## 6. Critérios de classificação

O `UrlClassifier` aplica as seguintes regras:

| Status | Regra |
|---|---|
| `FRAUD` | Existe motivo que confirma fraude ou a pontuação é `>= 70`. |
| `SUSPICIOUS` | A pontuação é `>= 25` ou as verificações necessárias não foram concluídas. |
| `TRUSTED` | A pontuação é `< 25` e a reputação foi consultada, o endereço usa HTTPS, o TLS é válido e o DNS foi resolvido. |

A pontuação final é limitada a 100. Uma falha na consulta de reputação ou a impossibilidade de confirmar DNS/TLS não deve ser confundida com uma resposta segura.

## 7. Google Safe Browsing

A integração utiliza o Google Safe Browsing v5 para consultar se os endereços correspondem a ameaças conhecidas.

A implementação recebe uma chave de API por meio de configuração e interpreta os tipos de ameaça retornados pelo serviço. A consulta depende de conectividade e de uma chave válida. Na linha de comando, a chave é lida da variável de ambiente `SAFE_BROWSING_API_KEY`.

**Segurança:** nunca grave a chave de API diretamente no código, em arquivos versionados, em páginas web ou em código distribuído ao usuário. Utilize um mecanismo local ou seguro apropriado ao ambiente.

## 8. Modelos de resultado

O modelo `ScanResult` reúne informações como:

- `originalUrl`: URL informada originalmente.
- `finalUrl`: destino final identificado.
- `hostname`: host do destino final.
- `status`: classificação de segurança.
- `riskScore`: pontuação de risco.
- `reasons`: motivos que contribuíram para a classificação.
- `redirectChain`: sequência de redirecionamentos.
- `verification`: informações sobre as verificações realizadas.

Esses dados formam a base para a futura comunicação com o aplicativo Android e com a demonstração web.

## 9. Testes

Os testes automatizados verificam as regras do motor e o comportamento das integrações usando implementações simuladas (*fakes*). Assim, os cenários podem ser validados sem depender de chamadas reais a serviços externos.

Os testes não acessam a internet: a rede é simulada, e os testes de TLS usam um servidor HTTPS local do próprio JDK. Na pasta do backend, onde estão `gradlew` e `build.gradle.kts`, execute:

```bash
./gradlew cleanTest test
```

Consulte os resultados da execução para confirmar a quantidade de testes aprovados.

## 10. Execução manual

O projeto possui uma CLI com dois modos. O modo `--offline` aplica só as heurísticas estáticas, sem internet:

```bash
./gradlew run --args="--offline https://paypa1.com https://www.nubank.com.br http://192.168.0.1/login"
```

Sem `--offline`, a CLI executa a análise completa (redirecionamentos, DNS, TLS, RDAP e Safe Browsing) e usa a internet. Defina a chave apenas no seu terminal, sem gravá-la em arquivos versionados:

```bash
export SAFE_BROWSING_API_KEY="sua-chave"
./gradlew run --args="https://google.com https://bit.ly/exemplo"
```

Sem a chave, nenhum link é classificado como `TRUSTED`, porque a reputação não foi consultada.

## 11. Limitações e integração

- A consulta ao Safe Browsing depende de conectividade e de uma chave válida.
- Falhas de rede, tempos-limite ou serviços indisponíveis resultam em verificações incompletas e classificação `SUSPICIOUS`.
- O aplicativo Android e a demonstração web ainda não consomem o motor.
- A lista de marcas do `BrandCatalog` é um ponto de partida e deve ser revisada pelo grupo para evitar falsos positivos.

Consulte também:
- [Funcionamento esperado do aplicativo](FUNCIONAMENTO_DO_APP.md)
- [Documentação do projeto](DOCUMENTACAO_DO_PROJETO.md)