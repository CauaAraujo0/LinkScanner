# LinkScanner Android

Aplicativo Android nativo inicial do LinkScanner, desenvolvido em Kotlin e mantido como projeto Gradle independente do motor Kotlin/JVM em `BackEnd/`.

## Abrir no Android Studio

1. Abra o Android Studio.
2. Selecione **Open** e escolha a pasta `AndroidApp` deste repositório.
3. Aguarde a sincronização do Gradle.
4. Execute a configuração `app` em um emulador ou dispositivo Android.

Configuração declarada: Android Gradle Plugin 8.7.3, Kotlin Android plugin 2.0.21, JDK 17, compileSdk/targetSdk 35 e minSdk 23. O applicationId é `com.linkscanner.android`; a versão declarada é 0.3.0.

## O que esta versão contém

- Tela de scanner com entrada e validação de URLs HTTP/HTTPS.
- Análise local de sinais como HTTP, credenciais na URL, Punycode, IP direto, subdomínios, encurtadores, portas incomuns e termos de autenticação.
- Tentativa de seguir até cinco redirecionamentos por requisições HEAD.
- Verificações de DNS, TLS e idade do domínio via RDAP, quando as verificações de rede estão habilitadas.
- Exibição de pontuação, status, motivos e detalhes técnicos.
- Histórico local das últimas 10 análises usando SharedPreferences.
- Central de alertas baseada nos resultados guardados no histórico.
- Configurações de verificações locais, recebimento por compartilhamento, notificações, tema escuro e agente flutuante.
- Recebimento de texto/links por `Intent.ACTION_SEND`.
- Notificações por NotificationManager, com solicitação de permissão no Android 13 ou superior.
- Atalho flutuante LinKiller implementado por FloatingAgentService, WindowManager e serviço em primeiro plano.

## Limitações conhecidas

- Esta é uma versão inicial com analisador Android próprio. Ela **não está integrada** ao motor Kotlin/JVM de `BackEnd/`.
- O app Android **não consulta Google Safe Browsing**. A consulta v5 existe no backend separado.
- O app não classifica links como Confiável: quando não há indicadores locais suficientes, apresenta “Sem sinais locais — análise incompleta”.
- A análise Android não utiliza as mesmas regras/integrações do UrlClassifier do backend; resultados podem divergir.
- O histórico usa SharedPreferences, não Room/SQLite. SQLCipher e Android Keystore não estão implementados para esse armazenamento.
- Não há autenticação, WorkManager ou AccessibilityService.
- O LinKiller exibe uma bolha flutuante e atalhos; não monitora continuamente outros aplicativos nem lê automaticamente o conteúdo da tela. O app recebe links compartilhados explicitamente pelo usuário.
- Requisitos de RAM, bateria, tempo de resposta, FPS do overlay e compatibilidade entre dispositivos ainda precisam ser medidos e validados.

## Segurança

A ausência de sinais locais não garante que uma URL seja segura. HTTPS, DNS resolvido e certificado TLS válido também não comprovam, isoladamente, que o site seja legítimo. Nenhuma chave de API do Safe Browsing é incluída neste aplicativo.

Consulte também:
- [Levantamento de requisitos atualizado](../docs/LEVANTAMENTO_DE_REQUISITOS_ATUALIZADO.md)
- [Documentação do projeto](../docs/DOCUMENTACAO_DO_PROJETO.md)
- [Backend](../docs/BACKEND.md)
