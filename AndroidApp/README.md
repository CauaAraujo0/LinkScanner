# LinkScanner Android

Primeira versão Android nativa do LinkScanner, independente do backend JVM.

## Abrir no Android Studio

1. Abra o Android Studio.
2. Selecione **Open** e escolha a pasta `AndroidApp` deste repositório.
3. Aguarde a sincronização do Gradle.
4. Execute a configuração `app` em um emulador ou dispositivo Android.

Requisitos: Android Studio com suporte ao Android Gradle Plugin 8.7.3, JDK 17 e SDK Android 35.

## O que esta versão já contém

- Tela inicial para inserir um endereço.
- Validação básica de URLs HTTP/HTTPS.
- Análise heurística local: HTTP, credenciais na URL, Punycode, IP direto, muitos subdomínios, encurtadores, portas incomuns e termos de autenticação.
- Pontuação de risco explicável.
- Histórico local das últimas 10 análises.

## Limitações conhecidas

Esta é uma versão inicial offline. Ela **não** consulta Google Safe Browsing, não expande redirecionamentos e não verifica DNS ou certificados TLS. Por isso, nunca classifica um endereço como Confiável: mesmo sem indicadores locais, o resultado informa que a análise está incompleta. Os indicadores são sinais de atenção, não prova isolada de fraude.

Nenhuma chave de API é incluída no aplicativo.
