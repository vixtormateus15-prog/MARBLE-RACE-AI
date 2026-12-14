# Leitor Termux — MARBLE RACE AI

O Termux faz a captura via ADB sem fio, classifica localmente as 210 posições (15 × 14) e envia somente mudanças ao Firebase. O painel acompanha os eventos em tempo real. O APK antigo não participa da análise.

## 1. Preparar o Android
1. No Android, abra **Configurações → Sobre o telefone** e toque 7 vezes em **Número da versão** para liberar Opções do desenvolvedor.
2. Em **Opções do desenvolvedor**, ative **Depuração sem fio**.
3. Abra a tela de Depuração sem fio e escolha **Parear dispositivo com código**. Anote IP, porta de pareamento e código.
4. No Termux, execute:

```sh
pkg update -y
pkg install python android-tools -y
python -m pip install --upgrade pip
```

## 2. Baixar e conectar
Na pasta do projeto:

```sh
cd ~/marble-race-ai-repo
git pull origin main
cd termux-reader
pip install -r requirements.txt
adb pair IP_DO_CELULAR:PORTA_DE_PAREAMENTO
```

Digite o código mostrado pelo Android. Depois, na tela principal de Depuração sem fio, use o IP e a porta de conexão exibidos:

```sh
adb connect IP_DO_CELULAR:PORTA_ADB
adb devices
```

O dispositivo deve aparecer como `device`, não `unauthorized`.

## 3. Calibrar a grade
Deixe o jogo aberto na tela que mostra as 210 bolinhas e execute:

```sh
python reader.py configure
```

Informe em porcentagem a área retangular que contém apenas a grade (esquerda, topo, largura e altura). A calibração é salva em `config.json`. Se os pontos não coincidirem com as bolinhas, refaça a calibração.

## 4. Iniciar leitura em tempo real

```sh
python reader.py start
```

O Termux enviará uma grade quando as cores mudarem e atualizará o status a cada 10 segundos. Para manter a leitura enquanto usa outros aplicativos, mantenha o Termux em execução e desative a otimização de bateria para ele. O Android pode interromper ADB sem fio quando a rede ou a depuração for desligada.

## Importante
- Na primeira execução, confirme que o Firebase Authentication permite login anônimo.
- As regras atuais do banco exigem usuário autenticado e não são ampliadas por este leitor.
- A classificação inicial usa amostragem no centro das células e cores de referência; iluminação, transparência, animações e grade fora do retângulo podem exigir calibração/ajuste.
- A grade 15 × 14 é um quadro estático do histórico. Ela não revela por si só qual bolinha venceu uma corrida ao vivo. Para detectar vencedores, será necessário calibrar uma região da linha de chegada e analisar a sequência temporal do vídeo.
- A captura só funciona enquanto o Android autorizar e mantiver a Depuração sem fio ativa.
