# 102 ideias para o LibreCam

Geradas por 6 agentes em paralelo, cada um com 17 ideias de um tema, depois de ler o código do app.
Nenhuma é garantida como "nunca vista antes". Várias existem em apps de nicho. Confira antes de apostar.
Nada foi implementado.

## 1. Lentes e hardware (1-17)
1. **Foto-par ultra-wide + principal**: dispara duas lentes e guarda a segunda como contexto.
2. **Lente por distância de foco**: troca para a ultra-wide em macro (menos de 10 cm).
3. **Mapa de lentes reais**: tela com dados de cada lente física, e deixa fixar uma.
4. **Horizonte corrigido por giroscópio**: a foto sai salva já nivelada.
5. **Disparo bloqueado por tremor**: o obturador espera um instante de baixa vibração.
6. **Exposição pelo sensor de luz**: o sensor do aparelho calibra o EV inicial e sugere o flash.
7. **Detecção de dedo/lente suja**: compara a nitidez entre lentes e avisa antes da foto.
8. **Fill light ajustável**: o torch em níveis de intensidade (Android 13+).
9. **Flash de tela frontal calibrado**: a tela ilumina com a cor casada à cena.
10. **Fusão de ultra-wide para borda**: estende o enquadramento depois da captura.
11. **Perfil de lente por cena**: guarda lente, zoom e EV por tipo de cena.
12. **OIS/EIS comparados**: alterna e mostra o que cada lente suporta.
13. **Altitude e bússola no EXIF**: registra barômetro e direção da tomada.
14. **Alerta de lente muito próxima**: sugere trocar de lente antes do borrão.
15. **Ajuste por temperatura**: baixa a carga quando o aparelho esquenta.
16. **Foco híbrido ToF/profundidade**: usa o sensor de profundidade para foco e retrato.
17. **Câmera frontal + traseira juntas**: gravação simultânea (picture-in-picture).

## 2. Controles manuais (18-34)
18. **EV com orçamento de realces**: mostra a % de pixels estourados e trava no limite.
19. **Histograma + parade RGB**: distribuição por cor e por coluna da imagem.
20. **Zebra adaptativa por região**: listras só onde os realces passam do limiar.
21. **ISO/shutter com trava de brilho**: mudar o shutter compensa o ISO sozinho.
22. **Shutter "seguro contra tremor"**: faixa verde/vermelha usando o giroscópio.
23. **Foco manual com peaking e lupa**: bordas coloridas e zoom no ponto de foco.
24. **Régua de hiperfocal**: botão que foca na distância hiperfocal.
25. **Focus pull gravado**: interpola o foco entre dois pontos durante a gravação.
26. **Balanço de branco conta-gotas**: toque num cinza e vê Kelvin e tint.
27. **Bracket de balanço de branco**: 3 fotos com temperaturas diferentes.
28. **Bracket de exposição inteligente**: escolhe o número de quadros pelo contraste da cena.
29. **Looks com curva de tom**: presets parametrizados, exportáveis por arquivo ou QR.
30. **Presets por contexto automático**: o preset muda por luz, hora e lugar.
31. **Nível 3D com aviso de keystone**: avisa quando a inclinação vai distorcer a perspectiva.
32. **Guias de composição dinâmicos**: terços, espiral ou diagonais conforme o sujeito.
33. **ETTR de um toque**: sobe a exposição até quase tocar nos realces.
34. **Telemetria de exposição**: grava os ajustes na foto e permite repeti-los.

## 3. Processamento de imagem (35-51)
35. **Super-resolução por rajada**: funde quadros com micro-tremor para ganhar resolução real.
36. **DNG empilhado**: junta vários RAW num único DNG com pouco ruído.
37. **Remoção de objetos em movimento**: mediana temporal apaga pessoas e carros.
38. **Longa exposição sintética**: seda d'água e rastros de luz sem tripé.
39. **HDR próprio com mapa ao vivo**: escolhe as exposições e funde por região.
40. **Focus stacking macro**: varre o foco e funde as zonas mais nítidas.
41. **Correção de lente pelo perfil do aparelho**: usa a calibração do próprio sensor.
42. **Denoise guiado pelo ruído do sensor**: ajustado à ISO real.
43. **Bokeh por paralaxe de duas lentes**: mapa de profundidade ajustável depois.
44. **Ultra HDR / AVIF com gain map**: HDR real com fallback para SDR no mesmo arquivo.
45. **Horizonte e perspectiva pós-captura**: corrige usando a gravidade registrada no clique.
46. **Metadados computacionais em XMP**: histórico reprodutível de como a foto foi feita.
47. **Pré-disparo retroativo**: escolhe o quadro mais nítido de -300 a +100 ms.
48. **Astrofotografia com derotação estelar**: empilha quadros e compensa a rotação da Terra.
49. **Calibração de cor por cartão neutro**: perfil de cor por lente.
50. **Remoção de reflexo em vidro**: separa a camada de reflexo numa rajada.
51. **Modo documento**: retifica, funde e normaliza o fundo para PDF/WebP.

## 4. UI, gestos e acessibilidade (52-68)
52. **Obturador por estalo de dedos/sopro**: dispara por pico sonoro curto.
53. **Voz offline "diga queijo"**: comandos locais, sem rede.
54. **Zona do polegar adaptativa**: reposiciona os controles pela mão dominante.
55. **Zoom por giro de pulso**: o roll do giroscópio controla o zoom.
56. **Zoom por arrasto no obturador**: joystick de um polegar só.
57. **Háptica de enquadramento**: padrões de vibração para horizonte, rosto e terços.
58. **Narração de cena para TalkBack**: descreve em voz o que está no quadro.
59. **Tons sonoros de nivelamento**: o som muda de altura até nivelar.
60. **Alto contraste e reticle gigante**: foco visível em cenas claras.
61. **Obturador de tela inteira**: para tremor e mobilidade reduzida.
62. **Disparo por piscar ou sorriso**: alternativa de acessibilidade ao toque.
63. **Disparo por tapinha nas costas**: duplo toque detectado pelo acelerômetro.
64. **Volume como controle semântico**: alterna entre zoom, exposição e disparo.
65. **Gesto no ar**: a mão sobre o sensor de proximidade inicia a contagem.
66. **Menu radial no polegar**: pressão longa abre as ações em volta do dedo.
67. **Ações customizadas de acessibilidade**: TalkBack e Switch Access com customActions.
68. **Dock de cena em dobráveis**: modo mesa com preview em cima e controles embaixo.

## 5. Galeria, armazenamento e privacidade (69-85)
69. **Diário de receita por foto**: guarda as configurações e permite reaplicar.
70. **Cofre efêmero**: fotos criptografadas, abertas só com biometria.
71. **Lavanderia de metadados seletiva**: escolhe o que remover (GPS, modelo, data) ao compartilhar.
72. **Desfoque de rostos e placas ao compartilhar**: cópia borrada, original intacto.
73. **Álbuns automáticos por contexto**: agrupa por sessão, lugar e configuração.
74. **Triagem rápida de duplicatas**: swipe para escolher a melhor de fotos quase iguais.
75. **JPEG reduzido de forma inteligente**: recodifica fotos antigas à noite, sem perda perceptível.
76. **RAW arquivado com perda controlada**: ciclo de vida para negativos antigos.
77. **Envio por Wi-Fi/QR sem nuvem**: mini servidor local por 5 minutos.
78. **Compartilhamento rastreável**: ID oculto em cada cópia enviada.
79. **Backup incremental para pasta SAF**: compatível com Syncthing ou Nextcloud.
80. **Liberar espaço seguro**: só apaga o que o backup já confirmou por hash.
81. **Busca semântica offline**: "praia ao pôr do sol" com modelo local.
82. **Linha do tempo por técnica**: filtra por ISO, lente e flash.
83. **Perfis de privacidade por contexto**: GPS e nomes por zona (casa, trabalho).
84. **Nomes de arquivo por template**: {data}{lente}{formato}{contador}.
85. **Cápsula do tempo**: foto que se apaga ou se revela em data marcada.

## 6. Modos criativos e IA (86-102)
86. **Luz dourada preditiva**: avisa quantos minutos faltam para a hora azul.
87. **Regra dos terços viva**: guia o sujeito até o ponto forte e dispara alinhado.
88. **Caça às fotos**: desafios lúdicos validados por IA.
89. **Foto com paisagem sonora**: classifica 3 s de som e guarda como legenda.
90. **Exposição longa por empilhamento**: variação do item 38, com alinhamento por giroscópio.
91. **Eliminador de turistas**: mediana temporal com máscara de pessoas.
92. **Diretor de cena**: sugere qual plano falta numa sequência narrativa.
93. **Legenda poética on-device**: haicai ou legenda gerada no aparelho.
94. **Raio-X de composição**: linhas de força, espiral e mapa de saliência depois do clique.
95. **Mentor de exposição**: explica o histograma em linguagem simples.
96. **Paleta do momento**: extrai as cores dominantes ao vivo e exporta.
97. **Pintura com luz assistida**: mostra o traço enquanto você desenha.
98. **Focus stacking macro**: variação do item 40, com UI guiada.
99. **Cinema parallax 3D**: foto animada com profundidade estimada.
100. **Espelho de estilo**: ajusta tom e cor ao vivo para imitar uma referência.
101. **Foto de grupo sem piscadas**: dispara só com todos de olhos abertos.
102. **Caça-simetria**: detecta simetrias e padrões e guia o enquadramento.

---
**Observação:** alguns itens se repetem entre temas (38/90, 40/98, 37/91, 62/101, 47 e outros parecidos).
Por isso, as ideias realmente distintas são menos de 102. Dá para fundir os itens duplicados ou pedir mais ideias novas.
