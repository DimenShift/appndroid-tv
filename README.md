# Appndroid TV

Modificação **não oficial** do [Appndroid Store](https://github.com/IQ200Y/Appndroid-Store), feita para Android TV 9+. Não é endossada pelo autor original (IQ200Y / YunsFarqed). Licença GPL-3.0; veja `LICENSE` e `NOTICE`.

## Gerar o APK pelo GitHub (sem computador)

1. Crie um repositório e envie o conteúdo deste projeto para a raiz dele, incluindo a pasta `.github`.
2. Abra **Actions → APK** e aguarde.
3. Baixe o arquivo `appndroid-tv-apk` no fim da execução e extraia o APK.

No computador, com JDK 17 e Android SDK: `./gradlew :app:assembleRelease`.

## Instalar na TV

Copie o APK para um pen drive (ou use um app como Downloader ou Send Files to TV), abra-o na TV e permita "Instalar apps desconhecidos". No primeiro download, a loja pede a mesma permissão para si.

## O que faz

Catálogo F-Droid e IzzyOnDroid, GitHub Releases, apps de TV separados dos de celular, categorias, pesquisa, detalhes, downloads com progresso e verificação SHA-256, instalação pelo PackageInstaller (com confirmação), atualizações, instalados (abrir e desinstalar).

## O que não foi portado

- Google Play, APKPure, Uptodown, APKCombo, Aptoide, APKMirror e Archive.
- Abas editoriais (Today, Games, Arcade), vídeos e Liquid Glass.
- Instalação silenciosa (Shizuku, Dhizuku, Root), atualização automática em segundo plano e autoatualização.
- Histórico de versões, XAPK/APKS, pausar/retomar download, backup, tradução e outros idiomas (só português).

## Limites conhecidos

- A separação TV/celular usa o que o repositório declara (Leanback, banner ou capturas de TV). No GitHub, usa o nome do arquivo.
- O índice é baixado por HTTPS, mas sua assinatura não é verificada.
- Downloads param se o sistema encerrar o app.
- `test.keystore` é uma chave pública de teste. Troque-a antes de distribuir o app.

## App auxiliar do celular (1.1.0)

Interface estilo iOS (Liquid Glass, barra inferior flutuante, claro/escuro) e ícone adaptive próprio. Conecta na TV pelo código da aba Enviar da loja (mesma rede Wi-Fi, loja aberta na TV) e permite: buscar no catálogo e instalar na TV, destaques, instalados (abrir/desinstalar), atualizações (uma ou todas), downloads (cancelar/instalar), favoritos sincronizados, enviar APK do celular, enviar link (inclusive pelo Compartilhar), adicionar repositório GitHub, controle da loja (abas, busca, voltar, volume), histórico, exportar/restaurar lista, atualizar catálogo, limpar APKs baixados e o login Google Play pelo celular.
