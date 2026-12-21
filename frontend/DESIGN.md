# IntelliExam Design System (BoardUI × Bencho × HeroUI Pro)

## 1. Visual Direction
- **Canvas & Floating Shell (BoardUI)**: Cool neutral zinc canvas (`#F7F7F8`) with a **floating white sidebar** (`244px`, `12px` inset, `16px` radius, `1px solid rgba(9, 9, 11, 0.08)` border) and clean floating content cards. No heavy dark walls or legacy teal gradients.
- **Color Palette (Neutral Zinc + Indigo Accent)**:
  - Canvas: `#F7F7F8` · Surface: `#FFFFFF` · Subtle fill: `#F4F4F5`
  - Ink Primary: `#09090B` · Secondary: `#52525B` · Muted: `#71717A`
  - Accent Ramp: `#4F46E5` (Indigo 600), `#6366F1` (Indigo 500), `#EEF2FF` (Indigo 50)
  - Primary CTA: `#18181B` (Obsidian) / `#4F46E5` (Indigo) with tactile inner top-highlight
  - Semantic Deltas: Emerald `#10B981` (`#ECFDF5`), Rose `#F43F5E` (`#FFF1F2`), Amber `#D97706` (`#FFFBEB`)
- **Proportions & Asymmetric Bento Grids**:
  - Admin Dashboard: 4-col Stat Cards → `7fr : 5fr` asymmetric chart row (Token Breakdown + Quota Radial/Progress) → Full-width Data Table.
  - Teacher AI Studio: 3-col Stat Cards → `5fr : 7fr` asymmetric workspace (42% Courseware Vault + 58% AI Generation & Draft Queue).
  - Student Learning Report: `7.5fr : 4.5fr` top split (AI Diagnosis Hero + Radar/Gauge Mastery Card) → 4-col Stat Cards → 2-col Findings & Action Plan.
- **Bencho Tactile Micro-Interactions**:
  - Spring curve `cubic-bezier(0.34, 1.45, 0.64, 1)` on segmented thumb, tactile `scale(0.965)` press feedback, spinning refresh icons, shimmer skeletons, and staggered spring reveal on every data load.
