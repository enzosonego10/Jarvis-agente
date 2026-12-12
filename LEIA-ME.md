# Jarvis – celular + computador

Dois pedaços:
- **app/** → vira o `app-debug.apk` que você instala no celular.
- **pc/** → programa que roda no computador e obedece ao celular pelo Wi-Fi.

## 1. Pegar as chaves
1. **Gemini** (o cérebro, gratuita): aistudio.google.com → "Get API key".
2. **Picovoice: não precisa mais.** Sem essa chave, o app reconhece a palavra "Jarvis" sozinho, dentro do celular, sem conta e sem internet (usa o Vosk, que o GitHub baixa na hora de gerar o APK). Se um dia você conseguir a chave, é só colar no app e ele passa a usar a Picovoice, que costuma escutar melhor de longe.
3. **Fish Audio** (a voz do Jarvis): fish.audio/app/api-keys → criar uma chave. A voz já vem preenchida no app: "Jarvis (UCM) - Português Brasileiro". Se deixar o campo da chave vazio, ou se o Fish falhar, o Jarvis fala com a voz do Android.

## 2. Gerar o APK (o GitHub compila pra você)
1. Crie uma conta em github.com e um repositório novo (privado) chamado `jarvis`.
2. Em "uploading an existing file", arraste **tudo** desta pasta, inclusive a pasta `.github`. Clique em "Commit changes".
3. Abra a aba **Actions**. O "Build APK" roda sozinho (leva uns 5 minutos). Quando ficar verde, entre nele e baixe **jarvis-apk** no fim da página.
4. Extraia o zip: dentro está o `app-debug.apk`.
5. Se ficar vermelho, copie o texto do erro e mande pra mim.

## 3. Instalar no celular
1. Passe o `app-debug.apk` pro celular (cabo, Drive ou WhatsApp) e abra. Permita "instalar de fontes desconhecidas".
2. Abra o app, cole as chaves e toque em **Salvar**.
3. Toque em **Permitir abrir telas** e ative (é o que deixa o Jarvis criar alarmes com a tela apagada).
4. Em Configurações do Android → Apps → Jarvis → Bateria: escolha **Sem restrições**. Sem isso o Samsung desliga o Jarvis.

## 4. Ligar o computador
1. Com o Python instalado, dê dois cliques em `pc/iniciar_jarvis_pc.bat`.
2. Se o Windows perguntar sobre o firewall, permita em **redes privadas**.
3. A janela mostra o **IP** e o **código**. Coloque os dois no app e toque em **Testar ligação**. Celular e PC precisam estar no mesmo Wi-Fi.

## 5. Usar
Toque em **Ligar Jarvis** e diga "Jarvis". Na primeira vez ele leva alguns segundos para carregar a escuta. Depois do bip, fale o comando.
Se ele não reagir à palavra, toque em **Falar agora**: ele pula o "Jarvis" e já escuta o comando.
Exemplos:
- "que horas são" (responde na hora, sem internet)
- "abre o WhatsApp"
- "me acorda amanhã às 6 e meia"
- "marca dentista na sexta às 14 horas"
- "abre o YouTube no computador"

## Segurança
O código do computador impede que outro aparelho do Wi-Fi mande comandos. O programa do PC executa o que o celular pedir, inclusive comandos do sistema: use só em rede de casa.
