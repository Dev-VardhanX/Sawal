# Sawal Design System (`core/designsystem`)

Sawal uses a calm, modern, academic Material 3 design system defined under `app/src/main/java/com/devvardhan/sawal/core/designsystem/`. All feature screens consume these tokens and components (`DesignSystemUsageTest` enforces zero hardcoded hex colors or un-migrated raw Material buttons/cards/dialogs).

## 1. Color Palette (`Color.kt`)

### Brand & Surface Tokens
- **Primary (Academic Indigo):** `#3949AB` (`IndigoPrimary`) in light mode; `#BAC3FF` (`DarkIndigoPrimary`) in dark mode.
- **Secondary (Slate):** `#475569` (`SlateSecondary`) in light mode; `#CBD5E1` (`DarkSlateSecondary`) in dark mode.
- **Tertiary (Teal):** `#0F766E` (`TealTertiary`) in light mode; `#5EEAD4` (`DarkTealTertiary`) in dark mode.
- **Light Surfaces:** Background `#F8F9FC`, Surface `#FFFFFF`, SurfaceVariant `#E8ECF5`, OnSurface `#161922`, OnSurfaceVariant `#44495A`.
- **Dark Surfaces (True Dark):** Background `#0B0D12`, Surface `#141821`, SurfaceVariant `#232836`, OnSurface `#ECEEF5`, OnSurfaceVariant `#C2C7D6`.

### Semantic Colors (`SawalTheme.semanticColors`)
- **Live Accent (Warm Amber — reserved exclusively for Live indicators/pills):** `#F9A825` (`live`) with container `#FEF3C7` / `#5C3D00`.
- **Success (Green):** Semantic success and container tokens for completed/open/correct states.
- **Warning (Amber):** Semantic warning and container tokens for pending/flag/attention states.
- **Error (Red):** `#B3261E` (`LightError`) / `#FFB4AB` (`DarkError`) for destructive actions and validation/network errors.

## 2. Typography (`Type.kt`)

`SawalTypography` scales cleanly with system `font_scale` (verified up to `2.0x`):
- `displaySmall`: `32sp / 38sp` Bold
- `headlineMedium`: `26sp / 32sp` SemiBold
- `headlineSmall`: `22sp / 28sp` SemiBold
- `titleLarge`: `20sp / 26sp` SemiBold
- `titleMedium`: `16sp / 22sp` Medium
- `titleSmall`: `14sp / 20sp` Medium
- `bodyLarge`: `16sp / 24sp` Normal

## 3. Shapes & Spacing (`Shape.kt`, `Spacing.kt`)

- **Shapes (`SawalShapes`):** `extraSmall = 4dp`, `small = 8dp`, `medium = 12dp` (text fields), `large = 16dp` (cards and dialogs), `extraLarge = 24dp`.
- **Spacing (`SawalSpacing`):** `xs = 4dp`, `sm = 8dp`, `md = 12dp`, `lg = 16dp`, `xl = 24dp`, `xxl = 32dp`, `screenMargin = 16dp`, `minTouchTarget = 48dp`.

## 4. Components

- **Layout & Navigation (`SawalNavigationComponents.kt`):**
  - `SawalScaffold`: Standard screen wrapper with `SawalTopBar`, optional bottom bar, FAB, and `imePadding` / system bar insets.
  - `SawalTopBar`: Consistent top app bar with back button, title, optional subtitle, and action slots.
  - `SawalBottomBar`: 4-tab Material 3 `NavigationBar` (`Home`, `Subjects`/`Browse`, `Quizzes`/`History`, `Profile`) with optional numeric badge (used for Admin pending faculty approvals).
- **Buttons & Cards (`SawalButtonsAndCards.kt`):**
  - `PrimaryButton`, `SecondaryButton`, `TertiaryButton`, `DestructiveButton` (48dp+ min touch height; pass `Modifier.fillMaxWidth()` for standalone full-width actions).
  - `SawalCard` (`16dp` corners, `16dp` default content padding, subtle outline border).
  - `StatusPill` (`Live`, `Open`, `Draft`, `Ended`, `Pending`, etc.), `StatChip`, `SectionHeader`, `ActionRow`.
- **Inputs & Dialogs (`SawalInputsAndDialogs.kt`):**
  - `SawalTextField`, `SawalPasswordField`, `SawalDropdownField`, `SawalFilterChipRow`, `ConfirmDialog`.
- **Screen States (`SawalStates.kt`):**
  - `LoadingState`, `EmptyState`, `ErrorState`, `UiStateContent`.
