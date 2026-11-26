# Paleta e identidade visual do Linkscanner

Extraída do protótipo do Figma Make (arquivos `styles.css` e `LinkGuardApp.tsx` do antigo
`figma-frontend/`). Serve de referência para os temas, cores e layouts XML do app Android.
O nome do projeto é **Linkscanner** (o protótipo usava "LinkGuard", que foi abandonado).

## Tema claro (padrão)

| Uso | Cor | Observação |
|---|---|---|
| Cor principal (botões, ícones, textos de destaque) | `#087d78` | A mais usada no protótipo |
| Cor principal ao pressionar / mais escura | `#066b67` | |
| Texto sobre fundo claro (destaque) | `#176661` | |
| Texto principal | `#17343d` | |
| Texto secundário | `#29464d` | |
| Verde de apoio (bordas ativas) | `#4daaa5` | |
| Fundo da tela | `#f4f8f8` | |
| Fundos suaves de cartões e áreas | `#e7f4f2`, `#e9f5f3`, `#e8f5f2`, `#eaf5f3`, `#edf6f5`, `#f1f7f6`, `#d9efed` | São variações muito próximas; no Android basta escolher 2 ou 3 |
| Bordas | `#e0e9e9`, `#cfe6e3` | |
| Gradiente do banner | de `#087d78` para `#17343d` | |

## Cores dos três status (RF03)

O protótipo usa as cores padrão do Tailwind (famílias emerald, red e amber). Os valores em hexadecimal
abaixo são os equivalentes mais comuns; **confirmem no Figma** se o grupo quiser fidelidade exata.

| Status | Fundo | Borda | Texto / ícone |
|---|---|---|---|
| Confiável | `#ecfdf5` | `#a7f3d0` | `#047857` (alternativa `#065f46`) |
| Suspeito | `#fffbeb` | `#fde68a` | `#b45309` (alternativa `#92400e`) |
| Fraude | `#fef2f2` | `#fecaca` | `#b91c1c` (alternativa `#991b1b`) |

Rótulos usados na interface: **Confiável**, **Suspeito**, **Fraude** (no histórico, em maiúsculas).
Mensagem de fraude do protótipo: "Fraude detectada. Não acesse nem compartilhe este endereço."

## Modo Agente / Modo Noturno (RF08)

No protótipo é uma alternância manual nas Configurações (não segue o modo escuro do sistema).
Por isso, no Android, o mais simples é um tema escuro próprio trocado por código, e não `values-night`.

| Uso | Cor |
|---|---|
| Fundo da tela | `#08090a` |
| Fundo do banner do LinKiller | `#101114` |
| Fundo de cartões e seções | `#121316` |
| Barra lateral e cabeçalho | `#0d0e10` |
| Botão ao pressionar | `#202226` |
| Item de menu ativo | `#282a2f` |
| Bordas | `#27292d`, `#2c2e33` |
| Texto principal | `#f4f4f5` (ativo: `#fafafa`) |
| Texto secundário | `#a1a1aa` |
| Texto de dica (placeholder) | `#71717a` |
| Destaque que era verde no tema claro | `#e4e4e7` |

## Tipografia

O protótipo usa Arial/Helvetica. No Android, a fonte padrão do sistema (Roboto) é suficiente.

## Telas do protótipo

Início, LinKiller, Histórico, Alertas e Configurações. Correspondência com o documento de
requisitos: Início e Resultado (RF01, RF03, RF04), Histórico (RF05), Alertas (notificações),
LinKiller (RF06 e RF07), Configurações (RF08), Central de Ajuda "Precisa de ajuda?" (RF09).

## Imagens

Ver `linkkiller/LEIA-ME.md`.
