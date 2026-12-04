<img width="1672" height="941" alt="Fecha Tudo Plus" src="imagens/apresentacao.png" />

# Fecha Tudo Plus

App Android nativo (Kotlin + Jetpack Compose) que mostra quais aplicativos estão **realmente** rodando no seu aparelho e devolve o controle deles para você. Encerra apps em segundo plano, protege os que não podem ser fechados, bloqueia os que insistem em voltar e agenda limpezas para acontecerem sozinhas. Usa o **Shizuku** para permissões privilegiadas, sem root. Todo o estado fica salvo localmente (Room/SQLite) — sem servidor, sem conta, sem coleta de dados.

## ⚡ Em Execução

- Lista os processos ativos com a **memória real** que cada um ocupa, lida direto da tabela de processos do sistema.
- **Fechar Tudo** encerra todos de uma vez, em paralelo, ignorando automaticamente os protegidos.
- No menu de cada app: forçar parada, bloquear ou restringir, sem sair da tela.
- O cartão dos recentes some junto com o processo.

## 🛡️ Restritos

Aplicativos que **nunca** serão encerrados pelo Fechar Tudo.

- Na primeira abertura, o app pergunta ao Android quem exerce cada papel no aparelho — tela inicial, telefone, mensagens, teclado, relógio, câmera — e protege esses automaticamente. Nada de lista fixa: funciona em qualquer fabricante.
- O Shizuku e derivados entram protegidos também, já que encerrá-los derrubaria as próprias funções do app.
- Um botão devolve os padrões caso você remova algum sem querer.

## 🚫 Bloqueados

Aplicativos que devem parar assim que saem da tela.

- Enquanto o app está aberto, funciona normalmente. No instante em que você sai, o processo é encerrado.
- Recebe a **restrição profunda de segundo plano** — o mesmo que o Android aplica em "Bateria > Restrito". É isso que impede o app de se religar sozinho.
- Tudo é revertido ao desbloquear.
- Um app pode estar em Restritos e Bloqueados ao mesmo tempo: protegido do Fechar Tudo, mas encerrado ao sair do primeiro plano.
- **Atraso configurável por app**: arraste um cartão para a esquerda e defina uma margem em segundos ou minutos antes do encerramento — útil para compartilhar ou copiar algo rapidamente sem perder o bloqueio. Um toque no relógio que aparece no cartão ajusta ou remove esse atraso quando quiser.

## 🧹 Cache

Mostra os aplicativos instalados com o tamanho do cache de cada um, do maior para o menor — o mesmo número que aparece em Configurações > Apps > Armazenamento.

- **Limpar tudo** apaga o cache de todos os apps de uma vez, pelo próprio sistema (`pm trim-caches` via Shizuku). Fica bloqueado sem o Shizuku ativo ou com apps marcados.
- Toque nos apps para **escolher quais limpar**. Sem Shizuku, também funciona se a acessibilidade do Fecha Tudo Plus for ligada na mão (passo opcional no "Vamos preparar o aplicativo"). Como o Android não deixa o shell limpar o cache de um app específico, o Fecha Tudo Plus abre a tela de armazenamento de cada um e toca em **Limpar cache** sozinho, por acessibilidade. O serviço é ligado pelo Shizuku só durante a limpeza e desligado no fim.
- **Parada de emergência** durante a limpeza dos selecionados: botão vermelho **Parar** flutuando no topo da tela, por cima das Configurações, e atalho pelos botões físicos (padrão: segurar **Volume + e Volume −** juntos). O atalho pode ser trocado em **Configurações > Atalhos** (segurar só Volume −, só Volume +, ou nenhum).
- Só os arquivos temporários são apagados — logins, conversas e configurações dos apps continuam.
- O espaço liberado é medido de novo depois da limpeza: o número mostrado é o que realmente saiu.
- Apps do sistema ficam escondidos por padrão; o botão "Apps do sistema" mostra todos.

## 🗑️ Limpeza Geral

Uma aba com menus para limpezas mais profundas:

- **Aplicativos → WhatsApp / WhatsApp Business**: as mídias separadas por tipo — imagens, vídeos, documentos, áudios, notas de voz, notas de vídeo, GIFs, figurinhas, status, papéis de parede e fotos de perfil. Cada tipo tem as abas **Recebidos, Enviados e Privados** (quando o WhatsApp separa assim).
  - Toque para abrir no visualizador: foto com zoom, GIF e figurinha animados, vídeo, áudio/nota de voz com play, PDF página por página. Outros arquivos abrem em outro app.
  - Segure para selecionar; exclua um, vários ou tudo de uma vez.
- **APKs baixados**: procura todo arquivo `.apk` (e `.apks`, `.xapk`, `.apkm`) no armazenamento, com o ícone do app, para instalar ou excluir.
- **Prints**: todas as capturas de tela do celular em um lugar só.
- **Localizador de Sobras**: dados que pertencem a arquivos e aplicativos já apagados — pastas em `Android/data` e `Android/obb` de pacotes que não estão mais instalados. Cada item mostra o caminho completo antes de apagar. No Android 11+ precisa do Shizuku.
- **Limpador de Sistema**: miniaturas (`.thumbnails`), arquivos temporários (`.tmp`), logs fora das pastas do usuário e pastas vazias. Nunca toca em fotos, vídeos, músicas, documentos nem downloads.
- **Arquivos Duplicados**: arquivos idênticos (comparados por conteúdo, não pelo nome). A cópia mais antiga é sempre mantida — não dá para apagar todas as cópias de um arquivo.
- **Documentos**: um carrossel de categorias — PDF, Word, Excel, PowerPoint, Markdown, TXT, HTML, XML, SVG e outros. Textos, Markdown e XML abrem como texto; HTML e SVG aparecem desenhados.
- **Arquivos Grandes**: atalhos de 1 GB, 5 GB e 10 GB, ou o tamanho que você digitar (em MB ou GB).
- Nas Sobras e no Limpador de Sistema, tocar numa pasta **abre para olhar** o que tem dentro (só olhar, nada é apagado ali); a caixinha ao lado marca para apagar.
- No vídeo e no áudio: anterior, play e próximo juntos, e embaixo o volume (diminuir, mutar/desmutar, aumentar).
- Todas as listas podem ser ordenadas: **mais recentes primeiro** (padrão), mais antigos ou maiores. No visualizador, vídeos, áudios, fotos e PDFs têm **anterior/próximo**; as notas de voz tocam em sequência.
- Precisa do acesso a todos os arquivos: com o Shizuku ativo é concedido sozinho.

## 📅 Agendar

- Crie grupos com nome, escolha os apps, defina a ação e programe o horário — hora, minuto e até **segundos**.
- Três ações por grupo: **forçar parada**, **bloquear** ou **restringir**.
- Repetição por dias da semana, ou execução única numa data escolhida.
- Roda via alarme exato (`AlarmManager`), com o app fechado. Os alarmes são reancorados após reiniciar o aparelho.
- Toque no grupo para ver os apps; toque em Alterar para editar sem refazer nada.

## 🔲 Bloco de Acesso Rápido

Um bloco nas Configurações Rápidas do Android encerra os apps em execução direto da barra de notificações, sem abrir o aplicativo. As mesmas proteções valem: restritos, tela inicial e o próprio app ficam de fora.

## 🐕 Modo Cão de Guarda

Mantém o app funcionando de forma confiável mesmo em aparelhos que matam serviços em segundo plano de forma agressiva.

- Relança os serviços essenciais na hora em que a tela liga ou é desbloqueada, sem esperar uma checagem periódica.
- Reage também se o próprio app for arrastado para fora da tela de recentes.
- Vem **ligado por padrão**; pode ser desativado nas Configurações.

## 🌍 10 idiomas

🇧🇷 Português (Brasil) · 🇵🇹 Português (Portugal) · 🇺🇸 English · 🇪🇸 Español · 🇷🇴 Română · 🇫🇷 Français · 🇨🇳 中文 · 🇯🇵 日本語 · 🇰🇷 한국어 · 🇮🇳 हिन्दी

O idioma inicial vem do aparelho. A troca é instantânea, sem reiniciar a tela: um seletor no topo muda com um toque ou arrastando para cima e para baixo.

## 🎨 Interface

- **Material 3** com paleta própria, tema **escuro** (padrão) e **claro**.
- Efeito de **vidro** em cartões, selos, diálogos e barra inferior, com **intensidade ajustável de 0 a 100%** — ou desligado.
- Barra inferior flutuante com **vidro líquido de verdade**: refração SDF, dispersão cromática e brilho que acompanha a inclinação do aparelho.
- Navegação por deslize entre as abas.
- Ícone com selo indicando quais apps são do sistema.
- Modo imersivo: a barra de navegação do sistema fica escondida ao usar o app.
- Um resumo do que mudou aparece automaticamente a cada nova versão instalada.
- **Layouts** em Configurações > Aparência: **Neon** (padrão) — azul-marinho com faixas de luz roxa e azul em movimento, cartões de vidro escuro com borda lilás, botões roxos com brilho, títulos com a última palavra em degradê, anel de RAM e cartões de números na tela de apps em execução, telas vazias ilustradas e entrada suave em todas as páginas —, **Vidro** ou **Moderno** — fundo escuro com um brilho roxo e rosa desfocado girando devagar e pulsando (no estilo do fundo [Blurred, do Backseasy](https://backseasy.com/projects/blurred)), cartões escuros com borda fina e destaque roxo suave. Fontes e posição dos textos são as mesmas nos três.
- A escolha do layout é um **carrossel**: gire os cartões e o layout que parar no meio é aplicado na hora. As animações dos fundos e da entrada das páginas podem ser desligadas em Aparência, para celulares mais fracos.
- **Toque com mola e vibração suave** ao apertar botões, cartões e abas, ao trocar de aba arrastando e ao voltar (animação e vibração inspiradas no [GAMA](https://github.com/palincat/gama), licença MIT). Dá para desligar em Aparência.
- **Atalhos** em Configurações > Atalhos: atalho de emergência para parar a limpeza de cache.

## 📱 Compatibilidade

| | |
|---|---|
| **Android** | 8.0 (API 26) até o mais recente |
| **Arquitetura** | MVVM · Room/SQLite · DataStore · Coroutines |
| **Root** | Não é necessário |

Algumas funções dependem da versão: limpar o cartão dos recentes e a restrição profunda pedem Android 9+; o diálogo de adicionar o bloco rápido, Android 13+; o vidro líquido completo, Android 13+ (degrada sozinho abaixo disso).

## 🔌 Shizuku

O Android não permite que um app comum leia processos de outros aplicativos nem os encerre de verdade. O **Shizuku** concede esse acesso usando as permissões do shell de depuração, **sem root**.

Compatível com **Shizuku**, **Shizuku Plus**, **Shevery** e **Sui** — a detecção é feita pelo serviço em execução, não pelo nome do pacote, então qualquer derivado que implemente a API funciona.

Sem ele o app continua funcionando, mas o Android limita a leitura de processos e o encerramento. A tela avisa quando isso acontece, em vez de simular funcionamento.

Depois que o Shizuku é autorizado, o app concede sozinho, via shell, as demais permissões que dependeriam de telas separadas do Android — notificações, sobrepor outros apps, acesso de uso e a isenção de bateria — sem precisar passar por cada uma manualmente.

## 🔒 Privacidade

Nenhum dado sai do aparelho. O app **não declara nem a permissão de internet** — não existe caminho técnico para enviar nada a lugar nenhum.

- Sem conta, sem login, sem servidor
- Sem anúncios, sem rastreadores, sem estatísticas de uso
- Listas e agendamentos em banco local (Room/SQLite), configurações em DataStore
- Backup na nuvem desligado: desinstalar apaga tudo, e reinstalar começa do zero

## 🙏 Créditos

- **Shizuku** — [RikkaApps](https://github.com/RikkaApps/Shizuku) · Apache License 2.0
- **Liquid Glass Android** — [QWEA0](https://github.com/QWEA0/Liquid-Glass-Android) · MIT License

## 📄 Licença

Distribuído sob a licença MIT. Veja [LICENSE](LICENSE).
