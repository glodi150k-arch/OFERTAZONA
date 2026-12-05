# Ofertazona 2.0 — como colocar online (5 minutos, grátis)

O app agora guarda os produtos num servidor (Firebase Firestore, plano grátis).
Quem instalar o app depois vê todos os produtos que você já postou.
Sem essa configuração o app abre normalmente, mas não sincroniza nada.

## 1. Criar o servidor
1. Entre em https://console.firebase.google.com com sua conta Google e clique em **Adicionar projeto** (pode dar o nome "ofertazona"; pode desativar o Google Analytics).
2. No menu: **Build → Firestore Database → Criar banco de dados**. Escolha qualquer região (ex.: `southamerica-east1`) e o modo **produção**.
3. Aba **Regras**: apague tudo, cole o conteúdo do arquivo `firestore.rules` desta pasta e clique em **Publicar**.
4. No menu: **Build → Authentication → Vamos começar → Email/senha → Ativar**.
5. Aba **Users → Adicionar usuário**:
   - E-mail: `admin@ofertazona.app`
   - Senha: **o seu código do ADM** (mínimo 6 caracteres). É esse código que você digita no toque de 4 dedos.

## 2. Colar 2 dados no app
1. Engrenagem ⚙ ao lado de "Visão geral do projeto" → **Configurações do projeto**.
2. Copie o **ID do projeto** e a **Chave de API da Web** (aba Geral).
3. Abra `app/src/main/java/com/ofertazona/app/Config.kt` e troque os dois `COLE_AQUI...`.
4. Gere o APK de novo (GitHub Actions, como antes).

## Atualização: mensagens para todo mundo (DM)
Agora, na tela ADM, tem uma seção **"📣 Mandar aviso para todo mundo"**: escreva um título
e uma mensagem e toque em enviar. Todo celular que já tiver aberto o app pelo menos uma vez
recebe essa notificação (mesmo sem nenhum produto novo), do mesmo jeito que recebe aviso de
oferta: a cada ~15 min em segundo plano, ou a cada 45 s com o app aberto.

**Importante:** como essa mensagem usa uma coleção nova no servidor (`broadcasts`), você
precisa republicar a regra: Firestore Database → aba **Regras** → apague tudo, cole de novo
o conteúdo de `firestore.rules` (já atualizado nesta versão) → **Publicar**. Sem isso o botão
de enviar vai dar erro de permissão.

## Como funciona
- **Produtos online:** ficam salvos no servidor para sempre. App novo baixa tudo ao abrir; fica uma cópia no aparelho para abrir sem internet.
- **Notificação:** ao publicar no ADM, os aparelhos recebem um aviso com a foto do produto. O app confere o servidor a cada ~15 min em segundo plano (limite do Android) e a cada 30 s com o app aberto. Tocar no aviso abre a loja.
- **Mensagem do aviso:** na tela ADM, seção 3, você edita a mensagem de cada postagem (com prévia). Em "Mensagem padrão" você muda o texto usado quando deixa em branco. `{loja}` e `{titulo}` são preenchidos sozinhos.
- **Wi-Fi:** o app mostra se está no Wi-Fi, em dados ou sem conexão (toque no selo no topo). Dá para ativar "Atualizar só no Wi-Fi".
- **Segurança:** o código do ADM não fica mais dentro do app: é a senha do usuário no Firebase.

## Observações
- Produtos que só existiam no seu celular (versão antiga) não sobem sozinhos: poste de novo pelo ADM.
- Android 13+ pede permissão de notificação na primeira abertura.
- Para trocar a logo: substitua `res/drawable/logo_app.png` e `res/mipmap-xxxhdpi/ic_launcher.png`.
- Aviso instantâneo (em segundos) exigiria Cloud Functions, que pede o plano pago do Firebase (Blaze). Dá para adicionar depois.
