# MARBLE RACE AI

Projeto independente para estudo e análise de corridas Marble Race.

## Objetivo
- Capturar a tela do jogo por meio de um aplicativo Android com autorização do usuário.
- Detectar cores e registrar resultados observados.
- Analisar o histórico e calcular indicadores estatísticos.
- Exibir sugestões somente quando os critérios mínimos de confiança forem atendidos.

## Estrutura
- `web/`: painel local de análise.
- `android-reader/`: aplicativo Android de captura de tela e leitura experimental.
- `docs/`: documentação, calibração e limitações.

## Estado atual
A interface web inicial está sendo preparada. A leitura automática ainda precisa ser calibrada com imagens reais do jogo. Nenhuma previsão é garantida; resultados de Marble Race podem ser aleatórios e o sistema não deve ser tratado como garantia de lucro.

## Executar o painel
Abra `web/index.html` em um navegador moderno. O painel inicial funciona localmente e não exige Firebase nem hospedagem.

## Privacidade e segurança
A captura de tela deve ser iniciada e interrompida pelo usuário no Android. O aplicativo não deve capturar outras telas sem consentimento.
