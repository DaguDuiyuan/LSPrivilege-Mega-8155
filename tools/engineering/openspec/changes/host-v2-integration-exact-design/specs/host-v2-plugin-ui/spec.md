## ADDED Requirements

### Requirement: Host composes plugin UI contributions around AttackRun

Host SHALL own the attack task entry, unified task shell, AttackRun controls, Session status and product-terminal presentation. An ordinary plugin contribution MAY provide domain-specific inputs and display content; it SHALL NOT own a universal full run page, product terminal or Session lifecycle. Host SHALL compose admitted contribution UI with shared theme, navigation, platform services and MessageRegistry without interpreting plugin fields.

#### Scenario: Diagnose contributes inputs and domain display

- **WHEN** Host presents a selected attack contribution
- **THEN** Host composes its admitted UI contributions inside the task shell while retaining AttackRun and Session ownership

### Requirement: Host displays compatible source UI

Host SHALL filter admitted Source Providers by the selected input slot's output type and domain. A selectable external Source Provider SHALL contribute its own Compose UI to the Host source flow; only Host/KSP-generated internal and Host builtin existing/import sources MAY omit custom UI. The attack contribution SHALL NOT enumerate Providers. Tool SHALL expose no UI.

#### Scenario: 43499 chooses an extraction source

- **WHEN** the user opens the source flow with no matching existing profile
- **THEN** Host offers compatible Source Providers and renders the selected provider's UI

### Requirement: Host status does not own product terminal

Host UI SHALL observe AttackRun and bounded Session state. A Session's Finished state SHALL describe only that attempt/session and its resource facts. The UI SHALL present one AttackRun product terminal only after Host determines no successor Session will be created; logs or progress SHALL NOT drive control flow or create product facts.

#### Scenario: An attempt finishes before retry policy resolves

- **WHEN** one Session reaches Finished but AttackRun may still create a successor
- **THEN** the UI shows attempt/session completion without presenting it as the AttackRun product terminal

### Requirement: One Host owner controls exact UI sessions

Host SHALL resolve UI by exact loaded plugin/module/extension identity, open a UI_SESSION service scope and hold the matching PluginSet generation until Composition detaches and all session work is closed. A later reload SHALL not silently rebind an open session. Closing UI SHALL NOT transfer or terminate an accepted AttackRun owner.

#### Scenario: Plugin updates while its page is open

- **WHEN** a later PluginSet selects the new version
- **THEN** the old page retains its exact generation until close and new navigation opens the new contribution

### Requirement: Plugin settings are state, not configuration authority

Plugins SHALL own setting type, defaults, validation and Compose controls while Host supplies namespaced atomic persistence and observation. CPU, retry count and similar execution preferences SHALL not be duplicated as authoritative configuration files unless the owning configuration repository explicitly defines them as content.

#### Scenario: Retry count changes

- **WHEN** the user edits an execution preference
- **THEN** validated namespaced state updates without creating a configuration revision

### Requirement: H3 UI contracts are migration facts only

The implemented H3 KMP shell, session owner, PluginContext and i18n mechanisms SHALL remain reusable. Historical Backend/Custom enumeration, Tool pages and fixed Host attack-result layout are migration facts; production H6 SHALL use Host-owned task entry and AttackRun/Session presentation with composable plugin contributions.

#### Scenario: H6 opens an attack task

- **WHEN** production integration is requested
- **THEN** it waits for approved AttackRun/Session UI mapping; no universal Consumer-owned full run page is required or permitted

### Requirement: RunPage separates inner decision, outer successor and new run

RunPage SHALL project coordinator-owned states rather than own retry lifecycle. An inner pending decision is shown while the same Session remains Running and returns only Continue or Stop. An outer overall decision is shown only after Session Finished and before AttackRun terminal; Continue creates a successor with frozen Q. A post-terminal Run again action creates a new AttackRun and reassembles Q. These states SHALL NOT share tokens, counters, deadlines or terminal semantics.

#### Scenario: Inner decision dialog is dismissed

- **WHEN** the user dismisses the dialog or UI becomes unavailable
- **THEN** the coordinator resolves Stop and cleanup for the current invocation; it does not create a successor
