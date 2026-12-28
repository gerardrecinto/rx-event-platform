# Accessibility

Built toward WCAG 2.0 AA. This is not an audit and not an ADA or Section 508 conformance claim.

| Criterion | What was done | How it was checked |
|---|---|---|
| 1.3.1 Info and relationships | Semantic headings, labelled fields, real table with headers | jest-axe, axe in Playwright |
| 1.4.1 Use of color | Status is written as text, not color alone | by inspection |
| 1.4.3 Contrast | Dark text on light, white on dark blue | axe |
| 2.1.1 Keyboard | Native controls only; scrollable table region is focusable | scripted Tab traversal |
| 2.4.3 Focus order | Form, filters, table, row actions in reading order | scripted Tab traversal |
| 2.4.7 Focus visible | Outline on every focused control | scripted Tab traversal |
| 3.3.1 Error identification | Errors are text and say what to do | unit tests |
| 4.1.2 Name, role, value | Row buttons name the member and NDC | axe, Testing Library queries by role |
| Reflow (a 2.1 criterion) | No page overflow at 320 px | scripted check, Pixel 7 test |

Not done: screen reader testing (VoiceOver, NVDA, JAWS), 200% text resize, testing with users. Automated tools catch only part of WCAG.
