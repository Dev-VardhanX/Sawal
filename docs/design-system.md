# Sawal Design System (`core/designsystem` & `core/designsystem/motion`)

Sawal uses a **neo-brutalist** Material 3 design system defined under `app/src/main/java/com/devvardhan/sawal/core/designsystem/`, sampled from `docs/design-reference/quiz-style.png`. All feature screens consume these tokens and components (`DesignSystemUsageTest` and `ColorUsageTest` enforce zero hardcoded hex colors outside `core/designsystem` and `feature/quiz/StudentShareCardRenderer.kt` / `feature/results/QuizResultsPdfLayout.kt`, and ban raw Material buttons/cards/dialogs/switches/checkboxes/radios/dropdowns/sliders).

## 1. Color Palette (`Color.kt`, `Theme.kt`)

### Light & Dark Tokens (`SawalTheme.neo`)
- **Light Surfaces:** Background `#F9FBFC` (`NeoOffWhite`), Surface `#FFFFFF` (`NeoWhite`), SurfaceVariant `#EEF2F6` (`NeoSurfaceMuted`), Ink / Border / Hard Shadow `#0A0A0C` (`NeoInk`).
- **Dark Surfaces:** Background `#0E1015` (`NeoDarkBg`), Surface `#171A21` (`NeoDarkSurface`), SurfaceVariant `#222631` (`NeoDarkSurfaceElevated`), Ink `#F3F5F8` (`NeoDarkInk`), Border `#D8DEE8` (`NeoDarkBorder`), Hard Shadow `#000000` (`NeoPureBlack`), Disabled Border `#7E8699` (`NeoDarkDisabledBorder`, >=3.0:1 against `#171A21`).
- **Lime Accent (`neo.lime`):** `#A3E635` (`NeoLime`) with `#0A0A0C` ink — used for primary selected pills, correct states, success highlights, bottom-bar active pill, launcher icon, and splash screen.
- **Secondary Purple (`neo.purple`):** `#8A3FFC` (`NeoPurple`) — satisfies >=4.5:1 with white text (`#FFFFFF`) and >=3.0:1 against `#0A0A0C` borders.
- **Code Block (`neo.codeBackground`):** `#0B0B0D` (`NeoCodeBackground`) with `#F3F4F6` (`NeoCodeInk`) and `#A3E635` (`NeoLime`) inline code accents.

### Semantic Colors (`SawalTheme.semanticColors`)
- **Live Accent:** `#FBBF24` (`NeoAmber`) with container `#FEF3C7` / `#4A3300`.
- **Success:** `#A3E635` (`NeoLime`) with `#0A0A0C` on-success.
- **Warning:** `#FBBF24` (`NeoAmber`).
- **Danger / Error:** `#D92D20` (`NeoCoralDanger`) in light mode, `#FF6B6B` (`NeoCoralDark`) in dark mode.

## 2. Borders, Hard Shadows & Tactile Press (`NeoModifiers.kt`)

- **Border width:** `2.5.dp` (`SawalNeoTokens.borderWidth`) on cards, option cards, pills, chips, buttons, text fields, dialogs, bottom sheets, top bar bottom edge, and bottom bar top edge.
- **Hard shadow:** `Modifier.hardShadow(offset = 4.dp, color = neo.shadow, shape = ...)` draws an unblurred solid offset drop shadow behind the element.
- **Tactile press:** Interactive elements use `rememberNeoPressOffset()` / `neoPressTranslation()` so pressing translates `(x, y)` down-right into the shadow while the shadow shrinks to `0.dp` (disabled when `SawalTheme.motionPolicy.animationsEnabled == false`).
- **Dashed border:** `Modifier.dashedNeoBorder(...)` for empty/dropzone/unselected placeholders.

## 3. Typography (`Type.kt`)

- **Display / UI Font:** Bundled static **Space Grotesk** (`res/font/space_grotesk_regular.ttf`, `medium`, `bold`; SIL OFL 1.1, documented in `docs/third-party-notices.md`) with clean scaling up to `2.0x` `font_scale`.
- **Code Font (`SawalCodeTextStyle`):** `FontFamily.Monospace`, `13sp` / `19sp` line-height for fenced and inline code blocks inside questions, options, explanations, and format guides.

## 4. Motion Layer (`core/designsystem/motion/`)

- **`MotionTokens.kt`:** Named springs (`NeoSpringPress`, `NeoSpringReveal`, `NeoSpringPodium`) and durations (`MotionDurations`).
- **`MotionPolicy.kt`:** `LocalMotionPolicy` / `SawalTheme.motionPolicy` governed by both system `Settings.Global.ANIMATOR_DURATION_SCALE != 0f` and the in-app `"Animations and haptics"` toggle (`SharedPreferences("sawal_motion_prefs")`, key `"animations_and_haptics"`).
- **`MotionComponents.kt`:** `staggeredFadeUp`, `rememberAnimatedScoreCounter`, `NeoConfettiBurst`, `LivePulsingDot`.

## 5. Components & Branded Outputs

- **Navigation (`SawalNavigationComponents.kt`):** `SawalScaffold`, `SawalTopBar` (with `2.5dp` bottom border), `SawalBottomBar` (with `2.5dp` top border, lime active pill, numeric badge), `SawalTabRow`, `SawalDropdownMenu`.
- **Buttons & Cards (`SawalButtonsAndCards.kt`):** `PrimaryButton` (optional `showArrow`), `SecondaryButton`, `TertiaryButton`, `DestructiveButton`, `SawalFab`, `SawalCard` (must use opaque `containerColor` so `hardShadow` does not bleed through), `StatusChip`, `SawalWordmark` (`Sawal.`), `TimerPill`, `CounterPill`, `SawalProgressBar`, `SegmentedProgressBar`, `CodeBlock`, `StatTile`, `SawalSnackbarHost`.
- **Inputs & Dialogs (`SawalInputsAndDialogs.kt`):** `SawalTextField`, `SelectField`, `SawalFilterChip`, `LetterBadge`, `OptionCard`, `SawalSwitch`, `SawalCheckbox`, `SawalRadioButton`, `ConfirmDialog`, `SawalDialog`, `SawalBottomSheet`.
- **States (`SawalStates.kt`):** `LoadingState` (bouncing neo blocks), `EmptyState`, `ErrorState`, `SawalPullToRefreshBox`.
- **Code-in-Questions (`CodeFormattedText.kt`):** `CodeMarkdownParser` + `FormattedQuestionText` rendering triple-backtick `CodeBlock`s and single-backtick inline code spans across quiz players, reviews, question bank, question form preview, and import preview.
- **Branded Exports:** `StudentShareCardRenderer` (`1080x1350` neo share card PNG) and `QuizResultsPdfLayout` (`"Sawal."` + lime accent A4 PDF header).
