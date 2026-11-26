# LinkScanner: documentação do projeto

**Atualizado em:** 26/11/2026  
**Disciplina:** Maturidade em Desenvolvimento de Software  
**Grupo:** Lucas Correia, Cauã Castro, Maycon Douglas, Lucas Itaparica, Samuel Feliciano e Eduardo Texeira

Este documento resume a arquitetura e o estado atual do repositório. Para a rastreabilidade detalhada dos requisitos funcionais e não funcionais, consulte [LEVANTAMENTO_DE_REQUISITOS_ATUALIZADO.md](LEVANTAMENTO_DE_REQUISITOS_ATUALIZADO.md).

---

## 1. Resumo do estado atual

O repositório possui dois componentes Kotlin independentes:

1. **Aplicativo Android nativo — `AndroidApp/`:** primeira implementação com tela de scanner, análise local, histórico, alertas, configurações, recebimento de links compartilhados, notificações e atalho flutuante LinKiller.
2. **Motor Kotlin/JVM — `BackEnd/`:** motor de análise com UrlClassifier, heurísticas, expansão de redirecionamentos, inspeção DNS/TLS/RDAP, consulta Google Safe Browsing v5, CLI, testes e demonstração web HTML.

**Os dois componentes ainda não estão integrados.** O aplicativo Android implementa seu próprio UrlAnalyzer e não chama o UrlClassifier nem o Google Safe Browsing do backend.

## 2. Aplicativo Android

O projeto independente está em `AndroidApp/`. Abra essa pasta no Android Studio.

Configuração declarada:
- Android Gradle Plugin 8.7.3;
- Kotlin Android plugin 2.0.21;
- compileSdk 35, targetSdk 35 e minSdk 23;
- Java/JVM target 17;
- applicationId `com.linkscanner.android`;
- versionName 0.3.0 e versionCode 3.

### Funcionalidades presentes

- Entrada e validação de URLs HTTP/HTTPS.
- Heurísticas locais para HTTP, credenciais, Punycode, IP, subdomínios, encurtadores, portas e termos de autenticação.
- Tentativa de seguir até cinco redirecionamentos por HEAD.
- Verificações de DNS, TLS e idade do domínio via RDAP, quando habilitadas.
- Exibição de status, pontuação, motivos e detalhes.
- Histórico local de até 10 análises em SharedPreferences.
- Alertas derivados do histórico.
- Preferências para verificações, recebimento de compartilhamentos, notificações, tema escuro e agente flutuante.
- Recebimento de texto/link via Intent.ACTION_SEND.
- Notificações com NotificationManager.
- Bolha flutuante por FloatingAgentService e WindowManager.

### Limitações do app

- Não consulta Google Safe Browsing.
- Não classifica como Confiável; abaixo do limiar local exibe “Sem sinais locais — análise incompleta”.
- Não utiliza o motor de análise de BackEnd/.
- Não utiliza Room, SQLCipher ou Android Keystore para o histórico.
- Não foram encontrados WorkManager ou AccessibilityService.
- LinKiller não monitora continuamente outros aplicativos nem lê automaticamente a tela; recebe links compartilhados explicitamente.
- Requisitos de RAM, bateria, tempo de resposta, FPS e compatibilidade ainda não foram medidos.

## 3. Motor Kotlin/JVM

O motor em `BackEnd/` mantém as regras de domínio separadas das implementações de rede.

Componentes centrais:
- `LinkParser`: interpreta e valida URLs.
- `StaticLinkAnalyzer`: heurísticas estáticas e motivos.
- `BrandCatalog` e `Similarity`: detecção de domínios semelhantes a marcas.
- `UrlClassifier`: coordena expansão, sinais técnicos, reputação e classificação.
- `RedirectExpander`: expansão de redirecionamentos.
- `DefaultHostInspector`, `HostChecks` e `RdapClient`: DNS, TLS e idade do domínio.
- `SafeBrowsingApi` e `SafeBrowsingThreatSource`: consulta Google Safe Browsing v5.
- `LinkscannerFactory`: monta as implementações reais.

O motor classifica como Fraude, Suspeito ou Confiável. Para ser Confiável, exige pontuação inferior a 25, reputação consultada, HTTPS, TLS válido e DNS resolvido. Os timeouts padrão do código projetam pior caso de 1,9 segundo; isso não equivale a medição real em rede.

A chave Safe Browsing é recebida por configuração. Na CLI, utiliza-se a variável de ambiente `SAFE_BROWSING_API_KEY`. Não coloque a chave no código versionado nem no APK.

## 4. Demonstração web

O backend possui uma demonstração HTML/CSS servida por `WebDemo.kt`. Ela é diferente do aplicativo Android e do protótipo Next.js/React gerado inicialmente pelo Figma Make.

Consulte [DEMONSTRACAO_WEB.md](DEMONSTRACAO_WEB.md) para instruções de execução.

## 5. Decisões e próximos passos

1. Integrar o AndroidApp ao motor Kotlin/JVM ou extrair o domínio comum para uma biblioteca compatível com Android.
2. Definir uma arquitetura segura para consulta ao Safe Browsing sem expor a chave no APK.
3. Decidir a política de histórico e implementar Room; avaliar SQLCipher/Keystore conforme os requisitos.
4. Validar compartilhamento, notificações e sobreposição em dispositivos reais.
5. Definir formalmente o escopo do LinKiller. Monitoramento de tela exige avaliação de privacidade, permissões e limites do Android; não está implementado hoje.
6. Medir requisitos não funcionais: RAM, bateria, tempo de resposta, FPS do overlay e compatibilidade.

Um resultado sem indicadores locais não garante segurança. A interface deve distinguir sinais locais, verificações concluídas e consultas indisponíveis.

---

Consulte também:
- [Levantamento de requisitos atualizado](LEVANTAMENTO_DE_REQUISITOS_ATUALIZADO.md)
- [Funcionamento do aplicativo](FUNCIONAMENTO_DO_APP.md)
- [Backend](BACKEND.md)
- [Android README](../AndroidApp/README.md)
