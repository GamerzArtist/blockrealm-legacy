# Frontier: Echo Reach

Preserves the original full Wildlight browser simulation and render pipeline. Builds on the prior independent pointer-owner, capture-release and dead-zone fixes. No existing world format replaced.

- Neutral dark launcher with custom selection menus, styled range inputs and switches, motion inspired by React Bits and Transitions.dev. Original CSS/JS implementation: no imported library assets or claim of native Android widgets.
- Pocket controls: independent look/joystick/jump/mining, release/cancellation, non-inverted look by default, adjustable sensitivity, optional vertical inversion, size, opacity, handedness and position. Not a freely draggable per-button editor.
- Echo Reach: new stepped crystal terrain, aurora sky, distinct eight-bone Sentinel model, three HP phases, shielded telegraph and vulnerable recovery. Open Realm Expeditions from pause with three crystals in survival, or free in Creative. Return through the expedition menu. Existing dimensions and portal cycle retained.
- Browser CI records screenshots and tests real simultaneous touches via Chromium CDP, state transitions, boss shield/damage, backups/save and world management. This is a smoke/regression test, not proof of absence of bugs or physical Android compatibility.

## Native parity gate

The separately published Android preview is NOT feature-equivalent. Do not ship another reduced APK as Frontier. The native port must integrate the complete gameplay, renderer/materials/shaders, audio, save and UI or demonstrate parity against the full browser baseline. Native controls must route each Android pointer ID to a persistent owner, even across gesture areas, and clear only the corresponding pointer on ACTION_POINTER_UP; ACTION_CANCEL must release all. Native release gates: multi-finger real-device gameplay, native UI controls, each mode, dimension and boss, inventory conservation, persistence, visual scene comparison, audio, thermal and sustained FPS testing. No WebView fallback without explicit permission.
