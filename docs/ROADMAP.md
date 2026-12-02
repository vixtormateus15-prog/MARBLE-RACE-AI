# Roteiro de desenvolvimento

## Etapa 1 — Painel local
- [x] Interface web inicial.
- [x] Registro local de resultados.
- [x] Frequência histórica por cor.
- [x] Filtro conservador para não sugerir sinais com poucos dados.

## Etapa 2 — Leitor Android
- [ ] Revisar e importar o código Android que já está no ambiente Termux.
- [ ] Implementar captura iniciada pelo usuário via MediaProjection.
- [ ] Criar tela de calibração das posições/áreas das bolinhas.
- [ ] Testar leitura em imagens reais e registrar taxa de erro.

## Etapa 3 — Integração e validação
- [ ] Enviar eventos detectados ao painel local.
- [ ] Evitar duplicar a mesma corrida.
- [ ] Comparar previsões com resultados posteriores em modo de teste.
- [ ] Só exibir sinal quando houver amostra suficiente e desempenho medido.

**Importante:** frequência histórica não é previsão confiável de eventos aleatórios. O modo de teste deve medir acertos e erros antes de qualquer uso real.