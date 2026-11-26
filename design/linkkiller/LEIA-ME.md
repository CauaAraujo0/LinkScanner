# Imagens do mascote LinKiller

Esta pasta guarda as imagens originais (PNG) do Agente LinKiller, exportadas do Figma Make.
**Elas ainda não estão aqui.** Não vieram no repositório que recebemos; só o `favicon.svg` veio
(e ele está em `design/`).

## Arquivos esperados

| Arquivo | Onde o protótipo usava | Nome no Android |
|---|---|---|
| `agent-base.png` | Mascote no tema claro (cabeçalho do LinKiller, ~64 px, e banner grande, ~224 px) | `agent_base` |
| `agent-dark.png` | Mascote no Modo Agente / noturno (mesmos lugares) | `agent_dark` |
| `app-agent.png` | Ícone pequeno no Modo Agente (~32 a 40 px) e favicon | `app_agent` |

## 1. Quem tem acesso ao Figma Make

1. Exportar as três imagens em **PNG com fundo transparente**, de preferência em tamanho grande
   (pelo menos 3 vezes o tamanho mostrado na tela, ou seja, cerca de 200 px para o ícone e 700 px
   para o banner).
2. Colocar nesta pasta (`design/linkkiller/`) com os nomes exatos da tabela acima.
3. `git add design/linkkiller` e fazer o commit.

## 2. Quem for montar o app Android (pode ser a mesma pessoa)

Regra do Android: nomes de recursos só podem ter **letras minúsculas, números e underscore**.
Hífen não é aceito. Por isso `agent-base.png` vira `agent_base.png`.

1. Copiar as imagens, já renomeadas, para `app/src/main/res/drawable-nodpi/`.
   (`nodpi` serve para imagem única, sem versões por densidade de tela. Se o Android Studio
   não tiver essa pasta, criar.)
2. Alternativa pelo Android Studio: aba **Resource Manager** (lateral esquerda), botão **+**,
   **Import Drawables**, escolher os PNGs e aceitar os nomes ajustados.
3. Usar no XML: `android:src="@drawable/agent_base"`.
4. Trocar `agent_base` por `agent_dark` por código quando o usuário ligar o Modo Agente
   (RF08). O protótipo troca manualmente, não pelo modo escuro do sistema.

Atenção: se o grupo quiser usar o mascote como **ícone do aplicativo** (o da tela inicial do
celular), não basta colocar em `drawable`. Use **New > Image Asset** no Android Studio, que
gera os arquivos certos em `mipmap`.

## Observação

O código-fonte do frontend antigo (Next.js + Payload) foi removido da branch principal por decisão
do grupo e ficou preservado no histórico do Git (tag `frontend-figma-final`). Para recuperar qualquer
arquivo dele:

```bash
git show frontend-figma-final:figma-frontend/public/favicon.svg
```
