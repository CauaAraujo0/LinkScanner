# Linkscanner: motor de análise de links (Kotlin/JVM)

Motor de análise do **Linkscanner**, aplicativo de segurança que classifica links como
**Confiável**, **Suspeito** ou **Fraude** e explica o motivo.

É Kotlin puro (sem dependência do Android), então roda na JVM, inclusive no GitHub Codespaces,
sem precisar do Android Studio. Quando o app Android for criado, este código será reaproveitado
direto nas camadas `domain` e `data/remote`.

> Para entender o projeto como um todo (requisitos, tecnologias, o que já está pronto e o que falta),
> leia **[docs/DOCUMENTACAO_DO_PROJETO.md](docs/DOCUMENTACAO_DO_PROJETO.md)**.

---

## Requisito: Java 17 a 23 (recomendado: 21)

O projeto usa o Gradle 8.11.1, que **não funciona com Java 24 ou superior**.
Os Codespaces atuais vêm com **Java 25** por padrão, então é preciso trocar a versão uma vez
em cada Codespace novo.

Confira a versão:

```bash
java -version
```

Se mostrar 25 (ou qualquer versão fora de 17 a 23), instale e ative o Java 21:

```bash
sdk list java | grep -E ' 21\.'          # procure um identificador como 21.0.9-tem
sdk install java 21.0.9-tem              # use o identificador exato que apareceu
sdk use java 21.0.9-tem
sdk default java 21.0.9-tem
java -version                            # deve mostrar 21
```

Se perguntar se deseja definir como padrão, responda `Y`.

## Rodar os testes

Na raiz do repositório (onde está o `gradlew`):

```bash
./gradlew --stop        # só necessário se você trocou de versão do Java
./gradlew cleanTest test
```

Na primeira vez ele baixa o Gradle e as dependências sozinho (alguns minutos).
O esperado é `BUILD SUCCESSFUL` e **43 testes** com `PASSED`.

## Testar links manualmente

Mostra os sinais de alerta de cada link, sem usar internet (somente heurísticas offline):

```bash
./gradlew run --args="https://paypa1.com https://www.nubank.com.br http://192.168.0.1/login"
```

Exemplos para experimentar: `https://itau-seguro.com`, `https://pineapple.com`,
`https://nubank.com.br.evil.xyz`, `https://exemplo.xyz/premio-gratis`.

---

## Se der erro

| Sintoma | Causa provável | Solução |
|---|---|---|
| `What went wrong: 25.0.x` (ou outro número de versão do Java) e `BUILD FAILED` | Java 24 ou superior | Siga a seção "Requisito: Java 17 a 23" acima |
| `Unsupported class file major version` | Java muito antigo | Use Java 17 a 23 |
| `sdk install java` diz "already installed" mas a versão não muda | O identificador veio vazio e instalou o padrão (25) | Rode `sdk list java \| grep -E ' 21\.'` e use o identificador exato |
| `Permission denied: ./gradlew` | Perdeu permissão de execução no envio | `chmod +x gradlew` |
| `gradlew: not found` ou erro de `gradle-wrapper.jar` | A pasta `gradle/wrapper/` não foi enviada | Reenvie a pasta `gradle/` completa |
| `Could not resolve ...` | Falha temporária de rede | Rode novamente |
| Acentos aparecem como `?` na CLI | Terminal sem UTF-8 | `export LC_ALL=C.UTF-8` e rode de novo |

Se o erro persistir, abra uma issue ou envie ao grupo a saída completa do comando
junto com o resultado de `java -version`.

---

## O que os testes cobrem

Os testes **não fazem chamadas reais**. A rede (DNS, certificado TLS, redirecionamentos) e o
Google Safe Browsing são simulados com *fakes*. Para consultar o Safe Browsing de verdade é preciso
uma chave de API (veja a documentação do projeto). **Nunca faça commit da chave.**

## Estrutura

```
.
├── build.gradle.kts            configuração do Gradle (Kotlin 2.1.20, Retrofit, JUnit...)
├── settings.gradle.kts
├── gradlew / gradle/wrapper/   Gradle Wrapper (fixa o Gradle 8.11.1)
├── docs/
│   └── DOCUMENTACAO_DO_PROJETO.md
└── src/
    ├── main/kotlin/com/linkscanner/
    │   ├── domain/             motor: parser, heurísticas, classificador
    │   ├── data/remote/        cliente do Safe Browsing v5
    │   └── Cli.kt              teste manual pelo terminal
    └── test/kotlin/            testes JUnit
```
