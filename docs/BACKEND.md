# Backend

## 1. Visão geral

O backend do LinkScanner contém o motor responsável por analisar URLs e produzir um resultado estruturado de segurança.

Ele foi desenvolvido em **Kotlin/JVM**, sem dependência do Android. Isso permite executar e testar a lógica na JVM e reaproveitá-la futuramente em outras camadas da aplicação.

O ponto central do processamento é a classe `UrlClassifier`, que coordena a interpretação da URL, as heurísticas estáticas, a expansão de redirecionamentos, as verificações técnicas e a consulta à base de reputação.

## 2. Tecnologias

- **Kotlin/JVM:** linguagem e ambiente de execução do motor.
- **Gradle:** build e gerenciamento das tarefas.
- **Retrofit:** comunicação HTTP com o serviço de reputação.
- **Google Safe Browsing v5:** consulta a endereços associados a ameaças conhecidas.
- **JUnit:** testes automatizados.

A configuração e as versões exatas estão no arquivo `build.gradle.kts`.

## 3. Organização em camadas

O código é organizado principalmente em dois grupos:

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

As implementações concretas de expansão de redirecionamentos e inspeção de host devem respeitar os contratos definidos em `Ports`.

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

A implementação recebe uma chave de API por meio de configuração e interpreta os tipos de ameaça retornados pelo serviço. A consulta depende de conectividade e de uma chave válida.

**Segurança:** nunca grave a chave de API diretamente no código, em arquivos versionados ou no frontend. Utilize um mecanismo local ou seguro apropriado ao ambiente.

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

Esses dados formam a base para a futura comunicação com o frontend.

## 9. Testes

Os testes automatizados verificam as regras do motor e o comportamento das integrações usando implementações simuladas (*fakes*). Assim, os cenários podem ser validados sem depender de chamadas reais a serviços externos.

Na pasta do backend, onde estão `gradlew` e `build.gradle.kts`, execute:

```bash
./gradlew cleanTest test
```

Consulte os resultados da execução para confirmar a quantidade de testes aprovados.

## 10. Execução manual

O projeto também possui uma CLI para experimentar as heurísticas offline:

```bash
./gradlew run --args="https://paypa1.com https://www.nubank.com.br http://192.168.0.1/login"
```

A CLI apresenta os sinais estáticos encontrados. Ela não substitui o fluxo completo do `UrlClassifier`, pois não executa por si só as verificações de DNS, TLS, redirecionamentos e Safe Browsing.

## 11. Limitações e integração

- A execução completa depende de implementações concretas dos contratos de expansão de URL e inspeção de host.
- A consulta ao Safe Browsing depende de conectividade e de uma chave válida.
- Falhas de rede ou serviços indisponíveis podem resultar em verificações incompletas e classificação `SUSPICIOUS`.
- O frontend web ainda não está integrado ao motor Kotlin.

Consulte também:
- [Funcionamento esperado do aplicativo](FUNCIONAMENTO_DO_APP.md)
- [Frontend](FRONTEND.md)
