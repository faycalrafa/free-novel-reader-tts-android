# Internationalization and accessibility

Canonical source for localized copy, direction, and inclusive interaction. Skip the locale-specific
parts only if `icm/_rules/11-stack-adapters.md` says the project is single-locale.

## 1. Localized copy

- Every user-facing string comes from the locale files or translation layer: labels, buttons,
  placeholders, errors, toasts, statuses, empty states, and `aria-label`/`title` text.
- Never hardcode display copy in a component, page, handler, or template.
- Keep 100% key parity across every supported locale; a missing key is a bug.
- Format numbers, currency, dates, and plurals through the locale-aware formatter.

## 2. Direction and layout

- Set the document `lang` and `dir` from the active locale.
- Use logical CSS properties (`margin-inline-start`, `padding-inline-end`, `text-align: start`)
  instead of physical left/right.
- Flip direction-sensitive icons, chevrons, drawers, and border sides deliberately.
- Test the longest locale string in the tightest layout.

## 3. Accessibility

- Every interactive control is keyboard reachable with a visible focus state.
- Inputs have an associated label; icon-only buttons have an accessible name.
- Dialogs trap focus and close on Escape; menus support arrow/Enter navigation.
- Do not use color alone to convey status; keep text/icon alternatives.
- Respect contrast targets for every theme and state, including disabled and muted text.
- Images have meaningful `alt` text or are marked decorative.

## 4. Verification

Run the project's i18n parity and boundary checks from `icm/_rules/11-stack-adapters.md`. Search new
UI for plain display strings before completion. Add a test for locale switching and RTL where the
project supports it.
