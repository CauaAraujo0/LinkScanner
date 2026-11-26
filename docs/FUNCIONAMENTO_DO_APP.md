# Funcionamento esperado do aplicativo

## 1. Visão geral

O **LinkScanner** é um aplicativo de segurança que analisa endereços da web para identificar características associadas a links maliciosos, tentativas de phishing, imitação de marcas e outros sinais de risco.

O resultado da análise deve ser apresentado em uma das três classificações:

- **Confiável**
- **Suspeito**
- **Fraude**

A classificação deve vir acompanhada de uma explicação. O objetivo não é apenas exibir um rótulo, mas ajudar o usuário a entender quais características do endereço motivaram o resultado.

## 2. Fluxo esperado de uso

1. O usuário informa ou cola um link no campo de análise.
2. O aplicativo encaminha o endereço para o motor de análise.
3. O motor valida e interpreta a URL.
4. São examinados sinais presentes no endereço, possíveis redirecionamentos, informações técnicas do domínio e reputação em uma base de ameaças.
5. O aplicativo apresenta a classificação e os motivos identificados.

Se o endereço não puder ser interpretado como uma URL HTTP ou HTTPS válida, a análise deve informar que a entrada é inválida, em vez de tratá-la como um resultado de segurança.

## 3. Informações apresentadas no resultado

O resultado de uma análise deve permitir que o usuário consulte:

- **Classificação:** Confiável, Suspeito ou Fraude.
- **Pontuação de risco:** valor de 0 a 100 calculado pelo motor.
- **Motivos:** lista de sinais que contribuíram para a classificação, ordenada por gravidade.
- **URL original:** endereço informado pelo usuário.
- **Destino final:** endereço alcançado após a expansão de redirecionamentos.
- **Cadeia de redirecionamentos:** sequência de endereços percorridos, quando houver.
- **Verificações realizadas:** disponibilidade de DNS, validade do certificado TLS e consulta à base de reputação.

Quando uma verificação não puder ser concluída, isso deve ser indicado claramente. A ausência de informação não deve ser apresentada como confirmação de segurança.

## 4. Critérios de classificação

As regras implementadas no motor Kotlin definem os seguintes critérios:

| Classificação | Critério |
|---|---|
| **Fraude** | Algum sinal confirma fraude ou a pontuação de risco é igual ou superior a 70. |
| **Suspeito** | A pontuação é igual ou superior a 25, ou as verificações necessárias não foram concluídas. |
| **Confiável** | A pontuação é inferior a 25 e a reputação foi consultada, o endereço usa HTTPS com TLS válido e o DNS foi resolvido. |

Uma consulta indisponível, por exemplo por falta de conexão ou de configuração da chave da API, não deve ser interpretada como uma resposta limpa da base de ameaças.

## 5. Sinais que podem elevar o risco

O motor pode considerar, entre outros, os seguintes sinais:

- Uso de HTTP sem HTTPS.
- Endereço baseado diretamente em IP.
- Uso de encurtadores de URL.
- Domínio recém-registrado ou certificado emitido recentemente.
- Terminações de domínio associadas a maior incidência de abuso.
- Quantidade incomum de subdomínios.
- Caracteres Unicode ou combinações de alfabetos que imitam domínios legítimos.
- Nomes parecidos com marcas conhecidas (*typosquatting*).
- Domínio oficial inserido como parte de outro endereço para induzir o usuário ao erro.
- Redirecionamentos excessivos ou para outro domínio.
- Correspondência com ameaças conhecidas na consulta ao Google Safe Browsing.

Esses sinais são indicadores para análise, não uma prova isolada de que todo endereço com determinada característica seja malicioso. A classificação considera a combinação das evidências e o resultado das verificações.

## 6. Limites e transparência

- Um resultado **Confiável** significa que os critérios técnicos definidos pelo projeto foram atendidos; não representa garantia absoluta de segurança.
- Um resultado **Suspeito** também pode ocorrer quando não foi possível concluir verificações importantes.
- Um resultado **Fraude** pode ser determinado por uma ameaça identificada na base de reputação, por sinais que confirmam fraude ou pela pontuação atingir o limite definido.
- As verificações dependentes de rede podem falhar por indisponibilidade do serviço, conexão ou configuração.
- A chave do Google Safe Browsing não deve ser exposta em páginas web, no código distribuído ao usuário nem versionada no repositório.

## 7. Relação com a implementação

Este documento descreve o comportamento esperado do produto e as regras presentes no motor Kotlin. O aplicativo Android ainda não foi criado e a demonstração web ainda não consome o motor. Portanto, o fluxo completo descrito aqui representa o objetivo funcional do aplicativo, não uma afirmação de que todas as etapas já estejam disponíveis em uma interface.

Consulte também:
- [Documentação do projeto](DOCUMENTACAO_DO_PROJETO.md)
- [Backend](BACKEND.md)