# Camera Minimal

Aplicativo Android nativo de câmera minimalista escrito em **Kotlin** e **Jetpack Compose (Material 3)** com **CameraX** (`Preview`, `ImageCapture`, `ImageAnalysis` e `Extensions`), focado em abertura instantânea, operação com uma mão e máxima qualidade possível no hardware do smartphone.

---

## Estrutura de Módulos

- `app/src/main/java/com/example/camera/`
  - `LensInventory.kt`: inspeção de lentes físicas via `Camera2CameraInfo` (ultra-angular, principal, telefoto e frontal), verificação de `ExtensionMode.NIGHT` / `HDR`, `LowLightBoost` e suporte a `RAW/DNG`.
  - `CameraController.kt`: gerenciamento de ciclo de vida do CameraX, seleção automática de lente, transições suaves de zoom, calibração natural (`Camera2Interop`: AWB automático, AF contínuo, redução de ruído em alta qualidade, nitidez moderada sem *oversharpening*), detecção automática de baixa luz via `ImageAnalysis` e foco/exposição por toque.
- `app/src/main/java/com/example/image/`
  - `PhotoStorageManager.kt`: captura em máxima resolução disponível (`ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY` + `CAPTURE_MODE_MAXIMIZE_QUALITY`), JPEG com qualidade `100`, suporte opcional a `RAW + JPEG` (`OUTPUT_FORMAT_RAW_JPEG`) e gravação via `MediaStore` na pasta `Pictures/CameraMinimal`.
- `app/src/main/java/com/example/settings/`
  - `CameraSettings.kt` e `SettingsRepository.kt`: persistência via Jetpack DataStore para ajustes opcionais (proporção `4:3`/`16:9`, formato `JPEG`/`RAW + JPEG`, modo noturno automático, calibração natural de cor, grade e resposta tátil).
- `app/src/main/java/com/example/ui/`
  - `CameraViewModel.kt`: orquestração reativa via `StateFlow`.
  - `CameraScreen.kt`: visor em tela cheia com gestos de pinça (zoom), toque (foco + controle de exposição EV), seletor rápido de lentes, slider discreto de zoom, botão de disparo central, alternância frontal/traseira e tratamento de permissões/erros.
  - `components/AdvancedSettingsSheet.kt`: painel opcional de ajustes avançados oculto da tela principal.
  - `components/QuickGallerySheet.kt`: visualização rápida das fotos salvas em `CameraMinimal` com atalho para abrir na galeria do sistema.

---

## Como abrir no Android Studio e gerar o APK

1. **Pré-requisitos**:
   - **Android Studio** (Ladybug / Meerkat ou superior) com **JDK 17+** e **Android SDK 36** instalados.
   - `minSdk`: **24** (Android 7.0) | `compileSdk` / `targetSdk`: **36** (compatível com Android 15/16 e bibliotecas Jetpack atuais).
2. **Abrir o projeto**:
   - No Android Studio, selecione **File > Open...** e aponte para a pasta raiz do projeto.
   - Aguarde o *Gradle Sync* concluir o download das dependências.
3. **Executar ou gerar APK**:
   - Para instalar direto em um aparelho físico via USB (recomendado para testar câmera real): clique em **Run (`▶`)**.
   - Para gerar o APK instalável manualmente:
     - Pelo menu do Android Studio: **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
     - Ou via terminal na raiz do projeto:
       ```bash
       gradle :app:assembleDebug
       ```
     - O APK gerado ficará em `app/build/outputs/apk/debug/app-debug.apk`.

---

## Limitações Conhecidas

- **Capacidades dependentes de hardware**: Lente ultra-angular (`0.5x`), `ExtensionMode.NIGHT`, `ExtensionMode.HDR`, `LowLightBoost` e captura `RAW/DNG` dependem do suporte exposto pelo fabricante via Camera2 / CameraX Vendor Extensions. Quando um recurso não existe no aparelho, o app faz *fallback* automático para a lente principal e JPEG de qualidade máxima sem falhas.
- **Qualidade ótica real**: A meta é obter a **qualidade máxima possível no smartphone** respeitando os limites físicos do sensor e da ótica do dispositivo — sem simular equivalência artificial a câmeras dedicadas *full-frame*.
- **Armazenamento e Permissões**: Em dispositivos com Android 10+ (API 29+), as fotos são salvas diretamente em `Pictures/CameraMinimal` via `MediaStore` sem exigir permissões amplas de leitura de galeria. Em Android 7–9 (API 24–28), solicita `WRITE_EXTERNAL_STORAGE` no primeiro disparo (com *fallback* para o diretório privado do app caso negado).
