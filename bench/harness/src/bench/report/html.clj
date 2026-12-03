(ns bench.report.html
  "Self-contained HTML pages for the benchmark: a combined or per-model
  overview and one skill page per skill. The Markdown summary in
  bench.report uses the same representative runs and counts."
  (:require [babashka.fs :as fs]
            [bench.report.markdown :as md]
            [bench.report.model :as model]
            [clojure.string :as str]
            [hiccup2.core :as h2]))

(def ^:private css "
:root {
  --paper: #f5f5f5;
  --paper-2: #ececec;
  --card: #ffffff;
  --ink: #2d3142;
  --muted: #4f5d75;
  --soft: #5a6580;
  --rule: rgba(45,49,66,0.12);
  --rule-strong: rgba(45,49,66,0.22);
  --accent: #bf4520;
  --accent-tint: rgba(191,69,32,0.08);
  --link: #2e5aa8;
  --ok: #2f6f4e;
  --ok-tint: rgba(47,111,78,0.10);
  --bad: #a63a2e;
  --bad-tint: rgba(166,58,46,0.09);
  --warn: #8a651f;
  --warn-tint: rgba(138,101,31,0.10);
  --font-serif: 'Instrument Serif', 'Noto Serif', Georgia, 'Times New Roman', serif;
  --font-sans: 'Geist', system-ui, -apple-system, 'Segoe UI', sans-serif;
  --font-mono: 'Geist Mono', ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

*, *::before, *::after { box-sizing: border-box; }
html { scroll-behavior: smooth; }
body {
  margin: 0;
  background: var(--paper);
  color: var(--ink);
  font-family: var(--font-sans);
  font-size: 16px;
  line-height: 1.55;
  -webkit-font-smoothing: antialiased;
}
a { color: var(--link); text-decoration: none; }
a:hover { text-decoration: underline; }
h1, h2, h3, h4 { font-weight: 500; line-height: 1.15; margin: 0; }
p { margin: 0; }
code, pre, .mono { font-family: var(--font-mono); }
code {
  font-size: 0.84em;
  background: rgba(45,49,66,0.06);
  padding: 0.08em 0.32em;
  border-radius: 3px;
}
pre { margin: 0; }

.shell {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 3rem;
  max-width: 1400px;
  margin: 0 auto;
  padding: 2.5rem 2rem 5rem;
}
.sidebar {
  position: sticky;
  top: 1.5rem;
  align-self: start;
  max-height: calc(100vh - 3rem);
  overflow: auto;
  padding-right: 1rem;
  border-right: 1px solid var(--rule);
}
.brand-wrap { margin-bottom: 2rem; }
.brand {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  color: var(--ink);
  margin-bottom: 0;
}
.brand-meta {
  margin-top: 0.4rem;
  padding-left: calc(13px + 0.65rem);
  font-family: var(--font-mono);
  font-size: 0.58rem;
  letter-spacing: 0.04em;
  color: var(--soft);
}
.brand:hover { text-decoration: none; }
.brand-mark {
  width: 13px; height: 13px;
  background: var(--accent);
  flex: 0 0 auto;
}
.brand b {
  display: block;
  font-family: var(--font-sans);
  font-size: 0.8rem;
  font-weight: 600;
  letter-spacing: -0.01em;
}
.brand span {
  display: block;
  font-family: var(--font-mono);
  font-size: 0.6rem;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: var(--muted);
}
.nav-title, .filter-head {
  font-family: var(--font-mono);
  font-size: 0.6rem;
  font-weight: 500;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: var(--soft);
  margin: 1.4rem 0 0.55rem;
}
.filter-label {
  font-family: var(--font-mono);
  font-size: 0.58rem;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--soft);
  margin: 0.6rem 0 0.28rem;
}
.nav a {
  display: block;
  color: var(--muted);
  font-size: 0.78rem;
  line-height: 1.35;
  padding: 0.22rem 0;
}
.nav a:hover { color: var(--ink); text-decoration: none; }
.nav a.sub, .nav .sub { padding-left: 0.85rem; font-size: 0.72rem; color: var(--soft); }
.nav a.active { color: var(--accent); }
.filter-group { display: flex; flex-wrap: wrap; gap: 0.3rem; margin-bottom: 0.55rem; }
.filter-btn {
  appearance: none;
  border: 1px solid var(--rule-strong);
  background: transparent;
  color: var(--muted);
  font-family: var(--font-mono);
  font-size: 0.62rem;
  letter-spacing: 0.02em;
  padding: 0.22rem 0.45rem;
  border-radius: 3px;
  cursor: pointer;
}
.filter-btn:hover { border-color: var(--ink); color: var(--ink); }
.filter-btn.active { background: var(--ink); border-color: var(--ink); color: var(--paper); }
.filter-count {
  font-family: var(--font-mono);
  font-size: 0.62rem;
  color: var(--soft);
  margin-top: 0.6rem;
}
.filter-reset {
  appearance: none;
  background: none;
  border: 0;
  padding: 0;
  color: var(--link);
  font-family: var(--font-sans);
  font-size: 0.7rem;
  cursor: pointer;
  margin-top: 0.35rem;
}
.filter-panel { margin-top: 1.4rem; border-top: 1px solid var(--rule); padding-top: 0.9rem; }
.filter-panel > summary { cursor: pointer; list-style: none; }
.filter-panel > summary::-webkit-details-marker { display: none; }
.filter-panel > summary::after { content: '+'; float: right; color: var(--soft); }
.filter-panel[open] > summary::after { content: '−'; }
.filter-panel > summary.filter-head { margin: 0 0 0.55rem; }
.filter-panel > summary.filter-head:hover { color: var(--ink); }
.nav-foot {
  margin-top: 2rem;
  padding-top: 1rem;
  border-top: 1px solid var(--rule);
  font-family: var(--font-mono);
  font-size: 0.6rem;
  line-height: 1.6;
  color: var(--soft);
}

main { min-width: 0; max-width: 980px; }
.hero { padding: 0.5rem 0 2.5rem; border-bottom: 1px solid var(--rule-strong); }
.eyebrow {
  font-family: var(--font-mono);
  font-size: 0.62rem;
  font-weight: 500;
  letter-spacing: 0.18em;
  text-transform: uppercase;
  color: var(--soft);
  margin-bottom: 0.85rem;
}
h1 {
  font-family: var(--font-serif);
  font-size: clamp(2.1rem, 4.6vw, 3.25rem);
  letter-spacing: -0.025em;
  max-width: 16ch;
  margin-bottom: 1rem;
}
.hero h1 a {
  color: inherit;
  text-decoration: underline;
  text-decoration-color: var(--rule-strong);
  text-decoration-thickness: 1px;
  text-underline-offset: 0.12em;
}
.hero h1 a:hover { color: var(--link); text-decoration-color: currentColor; }
.lede {
  font-size: 1.02rem;
  line-height: 1.6;
  color: var(--muted);
  max-width: 64ch;
}
.lede strong { color: var(--ink); font-weight: 600; }
.meta-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.5rem 1.4rem;
  margin-top: 1.6rem;
  font-family: var(--font-mono);
  font-size: 0.66rem;
  color: var(--soft);
}
.meta-strip > span {
  display: inline-flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 0.35rem;
}
.meta-strip b { color: var(--ink); font-weight: 500; }
.model-chips {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.35rem;
}
.meta-strip .model-chip {
  border: 1px solid var(--rule-strong);
  padding: 0.18rem 0.45rem;
  border-radius: 3px;
  color: var(--ink);
}
.section { padding: 3.2rem 0 0; }
#overview.section { padding-top: 0; }
.section-head { margin-bottom: 1.4rem; }
h2 { font-family: var(--font-serif); font-size: 2.1rem; letter-spacing: -0.02em; }
h3 { font-size: 1.15rem; letter-spacing: -0.01em; }
.section-desc { color: var(--muted); max-width: 70ch; margin-top: 0.6rem; }

.finding {
  display: flex;
  align-items: baseline;
  gap: 1rem;
  border-bottom: 1px solid var(--rule);
  padding: 1.1rem 0;
}
.finding .f-label {
  font-family: var(--font-mono);
  font-size: 0.6rem;
  font-weight: 500;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: var(--accent);
  white-space: nowrap;
}
.finding-lines { display: grid; }
.finding-lines p {
  font-family: var(--font-serif);
  font-size: 1.32rem;
  line-height: 1.4;
  letter-spacing: -0.01em;
  color: var(--ink);
  margin: 0;
}
.finding-body { max-width: 78ch; }
.finding .table-note {
  font-family: var(--font-mono);
  font-size: 0.64rem;
  line-height: 1.5;
  color: var(--soft);
  margin-top: 0.45rem;
}

.panel {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1.2rem;
}
.panel h3 { font-family: var(--font-sans); font-size: 0.9rem; margin-bottom: 0.9rem; }
.arm-chart { display: grid; gap: 0.72rem; }
.arm-row { display: grid; grid-template-columns: 8.2rem 1fr 5.6rem; align-items: center; gap: 0.7rem; }
.arm-name { font-size: 0.76rem; color: var(--ink); }
.arm-name span { display: block; font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); letter-spacing: 0.05em; }
.bar-track { height: 15px; background: var(--paper-2); border-radius: 2px; overflow: hidden; }
.bar { height: 100%; background: var(--muted); border-radius: 2px; }
.bar.control { background: #9aa3b2; }
.bar.auto { background: var(--muted); }
.bar.loaded { background: var(--accent); }
.bar.forced { background: var(--ink); }
.arm-value { font-family: var(--font-mono); font-size: 0.7rem; color: var(--ink); text-align: right; white-space: nowrap; }
.arm-value span { display: block; color: var(--soft); font-size: 0.64rem; }
.how-list { list-style: none; padding: 0; margin: 0; }
.how-list li { position: relative; padding-left: 1.1rem; margin-bottom: 0.7rem; font-size: 0.8rem; color: var(--muted); }
.how-list li::before { content: '—'; position: absolute; left: 0; color: var(--rule-strong); }
.how-list b { color: var(--ink); font-weight: 600; }
.how-note {
  margin-top: 0.9rem;
  padding-top: 0.8rem;
  border-top: 1px solid var(--rule);
  font-family: var(--font-serif);
  font-style: italic;
  font-size: 0.92rem;
  color: var(--muted);
}

.overview-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 1rem;
  margin-top: 1rem;
}
.disc-num {
  font-family: var(--font-serif);
  font-size: 2.05rem;
  line-height: 1;
  display: block;
}
.disc-sub { font-size: 0.76rem; color: var(--soft); margin-top: 0.4rem; display: block; }
.disc-rows {
  margin-top: 0.9rem;
  padding-top: 0.8rem;
  border-top: 1px solid var(--rule);
  display: grid;
  gap: 0.5rem;
}
.disc-rows > div {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 1rem;
  font-size: 0.78rem;
  color: var(--muted);
}
.disc-rows b { font-family: var(--font-mono); font-weight: 500; color: var(--ink); font-size: 0.74rem; white-space: nowrap; }

.skill-teasers { display: grid; grid-template-columns: 1.05fr 0.95fr; gap: 1rem; margin-top: 1.1rem; }
.skill-teaser {
  display: block;
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1.2rem;
  color: var(--ink);
}
.skill-teaser:hover { text-decoration: none; border-color: var(--rule-strong); }
.teaser-top { display: flex; justify-content: space-between; align-items: baseline; gap: 1rem; }
.teaser-top h3 { font-family: var(--font-serif); font-size: 1.45rem; white-space: nowrap; }
.teaser-top .runs { font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); }
.skill-teaser p { font-size: 0.78rem; color: var(--muted); margin: 0.55rem 0 0.9rem; }
.teaser-stat { display: flex; justify-content: space-between; align-items: baseline; font-family: var(--font-mono); font-size: 0.68rem; color: var(--soft); }
.teaser-stat b { color: var(--ink); font-weight: 500; }
.mini-track { height: 7px; background: var(--paper-2); border-radius: 2px; margin: 0.35rem 0 0.6rem; overflow: hidden; }
.mini-bar { height: 100%; background: var(--accent); }
.teaser-arms {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0.6rem;
  margin-top: 0.2rem;
  padding-top: 0.7rem;
  border-top: 1px solid var(--rule);
}
.teaser-arms .a-label {
  display: block;
  font-family: var(--font-mono);
  font-size: 0.62rem;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--soft);
  margin-bottom: 0.25rem;
  white-space: nowrap;
}
.teaser-arms b {
  display: block;
  font-family: var(--font-mono);
  font-size: 0.74rem;
  font-weight: 500;
  color: var(--ink);
  white-space: nowrap;
}
.teaser-verdict { margin: 0.45rem 0 0.1rem; }
.task-cards { display: grid; gap: 0.85rem; margin-top: 1.1rem; }
.task-card {
  display: block;
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1.15rem 1.25rem;
  color: var(--ink);
}
.task-card:hover { text-decoration: none; border-color: var(--rule-strong); }
.task-card-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 1rem;
}
.task-card-head h3 { font-family: var(--font-serif); font-size: 1.4rem; }
.task-card-meta {
  font-family: var(--font-mono);
  font-size: 0.64rem;
  color: var(--soft);
  text-align: right;
  white-space: nowrap;
}
.task-card-claim { font-size: 0.88rem; color: var(--muted); margin-top: 0.4rem; max-width: 78ch; }
.task-card-verdicts { display: flex; flex-wrap: wrap; gap: 0.4rem; margin-top: 0.65rem; }
.task-verdict {
  font-family: var(--font-mono);
  font-size: 0.62rem;
  color: var(--muted);
  border: 1px solid var(--rule);
  border-radius: 3px;
  padding: 0.16rem 0.38rem;
  background: var(--paper);
}
.task-verdict b { color: var(--ink); font-weight: 500; }
.task-card-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 0.7rem;
  margin-top: 0.85rem;
  padding-top: 0.75rem;
  border-top: 1px solid var(--rule);
}
.task-card-stats .a-label {
  display: block;
  font-family: var(--font-mono);
  font-size: 0.62rem;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--soft);
  margin-bottom: 0.22rem;
  white-space: nowrap;
}
.task-card-stats b {
  display: block;
  font-family: var(--font-mono);
  font-size: 0.72rem;
  font-weight: 500;
  color: var(--muted);
  white-space: nowrap;
}
.task-card-stats .with-skill b { color: var(--accent); }
.task-page .hero h1 { max-width: none; font-size: clamp(1.9rem, 3.6vw, 2.7rem); }
.task-page .hero { padding-bottom: 1.6rem; }
.task-page .section { padding-top: 2rem; }
.task-page .task-reading { margin-top: 1rem; }
.task-page .prompt { margin-top: 1.1rem; }
.task-page .checks { margin-top: 0.6rem; }
.verdict-panel {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1rem 1.1rem;
  margin-top: 1.2rem;
}
.vp-head { display: flex; align-items: center; gap: 0.55rem; margin-bottom: 0.55rem; flex-wrap: wrap; }
.vp-label { font-family: var(--font-mono); font-size: 0.58rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); }
.vp-detail { font-size: 0.86rem; color: var(--muted); max-width: 74ch; }
.install-line { margin-top: 0.85rem; font-family: var(--font-mono); font-size: 0.82rem; color: var(--muted); }
.install-line code {
  display: inline-block;
  max-width: 100%;
  overflow-x: auto;
  font-size: 1em;
  padding: 0.4rem 0.6rem;
  background: var(--paper-2);
  border: 1px solid var(--rule-strong);
  border-radius: 4px;
  color: var(--ink);
}

.tag {
  font-family: var(--font-mono);
  font-size: 0.64rem;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  border: 1px solid var(--rule-strong);
  border-radius: 3px;
  padding: 0.18rem 0.42rem;
  color: var(--muted);
}
.tag.warn { color: var(--warn); border-color: rgba(138,101,31,0.35); background: var(--warn-tint); }
.tag.bad { color: var(--bad); border-color: rgba(166,58,46,0.35); background: var(--bad-tint); }
.tag.ok { color: var(--ok); border-color: rgba(47,111,78,0.35); background: var(--ok-tint); }

.task-tags { display: flex; flex-wrap: wrap; gap: 0.4rem; margin-top: 0.6rem; }

.matrix { width: 100%; border-collapse: collapse; margin-top: 1.1rem; font-size: 0.82rem; }
.matrix th {
  text-align: left;
  font-family: var(--font-mono);
  font-size: 0.62rem;
  font-weight: 500;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--soft);
  padding: 0 0.55rem 0.45rem;
  border-bottom: 1px solid var(--rule-strong);
}
.matrix td { padding: 0.55rem; border-bottom: 1px solid var(--rule); vertical-align: top; }
.matrix tr:last-child td { border-bottom: 0; }
.matrix .model { font-weight: 600; white-space: nowrap; }
.cell-num { font-family: var(--font-mono); font-size: 0.82rem; color: var(--ink); white-space: nowrap; }
.cell-sub { display: block; font-family: var(--font-mono); font-size: 0.63rem; color: var(--soft); white-space: nowrap; margin-top: 0.12rem; }
.cell-num.ok { color: var(--ok); }
.cell-num.bad { color: var(--bad); }
.cell-num.muted { color: var(--soft); }
.bad-cell { color: var(--bad); font-weight: 600; }
.mono-cell { font-family: var(--font-mono); font-size: 0.74rem; color: var(--muted); white-space: nowrap; }
.subhead { font-family: var(--font-mono); font-size: 0.62rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); margin-top: 1.5rem; }
.matrix.compact td { padding: 0.4rem 0.5rem; }
.matrix.compact th { padding-bottom: 0.35rem; }

.dot { display: inline-block; width: 9px; height: 9px; border-radius: 50%; border: 1px solid var(--rule-strong); margin-right: 3px; vertical-align: -1px; }
.dot.on { background: var(--ink); border-color: var(--ink); }

.task-reading {
  margin-top: 0.65rem;
  padding-left: 0.8rem;
  border-left: 2px solid var(--rule-strong);
  font-family: var(--font-serif);
  font-style: italic;
  font-size: 0.92rem;
  line-height: 1.45;
  color: var(--muted);
  max-width: 74ch;
}
.task-reading b {
  font-family: var(--font-mono);
  font-style: normal;
  font-size: 0.62rem;
  font-weight: 500;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--soft);
  margin-right: 0.35rem;
}
.task-reading code { font-style: normal; }
.vignette-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; margin-top: 1rem; }
.vignette-card {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1rem;
  min-width: 0;
}
.vignette-card .v-label {
  font-family: var(--font-mono);
  font-size: 0.62rem;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--soft);
}
.vignette-card .v-caption { font-size: 0.82rem; color: var(--muted); margin: 0.25rem 0 0.6rem; }
.vignette-card pre {
  background: var(--paper);
  border: 1px solid var(--rule);
  border-radius: 3px;
  padding: 0.6rem;
  overflow-x: auto;
  font-size: 0.68rem;
  line-height: 1.45;
}
.table-note { margin-top: 0.35rem; font-family: var(--font-mono); font-size: 0.62rem; color: var(--soft); max-width: 74ch; }
.prompt {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1rem 1.1rem;
  margin-top: 1rem;
}
.prompt .p-body { font-size: 0.87rem; color: var(--ink); }
.prompt .p-body p { margin: 0; }
.checks { display: flex; flex-wrap: wrap; gap: 0.4rem; margin-top: 0.8rem; }
.check-chip {
  font-family: var(--font-mono);
  font-size: 0.64rem;
  color: var(--muted);
  border: 1px solid var(--rule);
  border-radius: 3px;
  padding: 0.18rem 0.42rem;
  background: var(--card);
}
.check-chip b { color: var(--ink); font-weight: 500; }

.arm-badge {
  font-family: var(--font-mono);
  font-size: 0.6rem;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  border: 1px solid var(--rule-strong);
  border-radius: 2px;
  padding: 0.12rem 0.34rem;
  color: var(--muted);
}
.arm-badge.auto { color: var(--ink); border-color: var(--rule-strong); }
.arm-badge.forced { color: var(--accent); border-color: rgba(191,69,32,0.4); background: var(--accent-tint); }
.arm-badge.control { color: var(--soft); }
.diff-wrap { margin-top: 0.55rem; }
.runs .diff-wrap { margin-top: 0; }
.diff-wrap summary { font-family: var(--font-mono); font-size: 0.58rem; color: var(--muted); cursor: pointer; }
pre.diff {
  margin-top: 0.4rem;
  background: var(--paper);
  border: 1px solid var(--rule);
  border-radius: 3px;
  padding: 0.5rem;
  max-height: 17rem;
  overflow: auto;
  font-size: 0.63rem;
  line-height: 1.4;
  white-space: pre;
}
pre.diff .add { color: var(--ok); }
pre.diff .del { color: var(--bad); }
pre.diff .hunk { color: var(--accent); }
pre.diff .meta { color: var(--soft); }

.ledger { margin-top: 1.3rem; }
.ledger > summary {
  cursor: pointer;
  font-family: var(--font-mono);
  font-size: 0.68rem;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--muted);
  padding: 0.5rem 0;
}
.ledger > summary:hover { color: var(--ink); }
.ledger-help { font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); margin-bottom: 0.65rem; }
.ledger-group { margin-top: 0.65rem; border-top: 1px solid var(--rule); }
.ledger-group > summary {
  cursor: pointer;
  padding: 0.42rem 0;
  font-family: var(--font-mono);
  font-size: 0.66rem;
  color: var(--muted);
}
.ledger-group > summary:hover { color: var(--ink); }
.table-scroll { overflow-x: auto; }
.runs { width: 100%; border-collapse: collapse; font-size: 0.76rem; }
.runs th {
  text-align: left;
  font-family: var(--font-mono);
  font-size: 0.62rem;
  font-weight: 500;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--soft);
  padding: 0 0.4rem 0.35rem;
  border-bottom: 1px solid var(--rule);
}
.runs td { padding: 0.42rem 0.4rem; border-bottom: 1px solid var(--rule); vertical-align: top; }
.runs tr:last-child td { border-bottom: 0; }
.runs .run-no { font-family: var(--font-mono); font-size: 0.64rem; white-space: nowrap; }
.runs .answer-excerpt { color: var(--muted); max-width: 26rem; }
.runs .run-links { font-family: var(--font-mono); font-size: 0.6rem; white-space: nowrap; }
.runs .run-links a { margin-right: 0.3rem; }
.claim { font-family: var(--font-mono); font-size: 0.62rem; letter-spacing: 0.04em; text-transform: uppercase; }
.claim.ok { color: var(--ok); }
.claim.bad { color: var(--bad); }
.claim.warn { color: var(--warn); }
.chk {
  display: inline-block;
  min-width: 1.25rem;
  text-align: center;
  font-family: var(--font-mono);
  font-size: 0.62rem;
  border-radius: 2px;
  padding: 0.06rem 0.22rem;
  margin-right: 0.12rem;
}
.chk.ok { color: var(--ok); background: var(--ok-tint); }
.chk.bad { color: var(--bad); background: var(--bad-tint); }
.chk.legend { color: var(--soft); background: var(--paper-2); }
.read-cell { font-family: var(--font-mono); font-size: 0.62rem; white-space: nowrap; }
.read-cell .dot { width: 7px; height: 7px; margin-right: 3px; }
.read-cell.on { color: var(--ok); }
.read-cell.off { color: var(--soft); }

.method-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 1rem; margin-top: 1.2rem; }
.method-grid .panel { padding: 1.05rem; }
.method-grid h3 { font-family: var(--font-mono); font-size: 0.62rem; letter-spacing: 0.1em; text-transform: uppercase; color: var(--soft); margin-bottom: 0.55rem; }
.method-grid p, .method-grid li { font-size: 0.75rem; color: var(--muted); }
.method-grid ul { padding-left: 1rem; margin: 0; }
.method-grid li { margin-bottom: 0.35rem; }
.source-links { margin-top: 1.2rem; font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); line-height: 1.8; }
.footer {
  margin-top: 3rem;
  padding-top: 1.2rem;
  border-top: 1px solid var(--rule-strong);
  display: flex;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
  font-family: var(--font-mono);
  font-size: 0.58rem;
  color: var(--soft);
}

@media (max-width: 1000px) {
  .shell { grid-template-columns: 1fr; padding: 1.5rem 1.2rem 4rem; }
  .sidebar { position: static; max-height: none; border-right: 0; border-bottom: 1px solid var(--rule); padding: 0 0 1.2rem; }
  .nav { display: flex; flex-wrap: wrap; gap: 0.25rem 0.9rem; }
  .nav a.sub { padding-left: 0; }
  .nav-title { width: 100%; margin-top: 0.8rem; }
  .overview-grid, .method-grid, .vignette-grid { grid-template-columns: 1fr; }
  .skill-teasers { grid-template-columns: 1fr; }
  main { max-width: none; }
}
@media (max-width: 620px) {
  .arm-row { grid-template-columns: 6.5rem 1fr 4.6rem; }
  .matrix { font-size: 0.76rem; }
  .matrix th, .matrix td { padding-left: 0.35rem; padding-right: 0.35rem; }
  .matrix .model { white-space: normal; min-width: 8rem; }
  .task-card-head { display: block; }
  .task-card-meta { text-align: left; margin-top: 0.35rem; }
  .task-card-stats { grid-template-columns: 1fr 1fr; }
  .runs .answer-excerpt { display: none; }
}
@media print {
  .sidebar, .ledger > summary, .run-links { display: none; }
  .shell { display: block; padding: 0; max-width: none; }
  .table-scroll { overflow: visible; }
  .section { break-inside: auto; }
  .panel, .task-reading, .prompt, .matrix { break-inside: avoid; }
  details[open] > summary { display: none; }
  a { color: var(--ink); text-decoration: none; }
  .hero h1 a { text-decoration: none; }
}
")

(def ^:private script "(function () {
  var state = { model: 'all', arm: 'all', loaded: 'all' };
  var buttons = Array.prototype.slice.call(document.querySelectorAll('.filter-btn'));
  function apply() {
    var shown = 0;
    Array.prototype.forEach.call(document.querySelectorAll('.run-row'), function (row) {
      var ok = (state.model === 'all' || row.dataset.model === state.model) &&
               (state.arm === 'all' || row.dataset.arm === state.arm) &&
               (state.loaded === 'all' || row.dataset.loaded === state.loaded);
      row.hidden = !ok;
      if (ok) shown += 1;
    });
    Array.prototype.forEach.call(document.querySelectorAll('.ledger-group'), function (g) {
      g.hidden = !g.querySelector('.run-row:not([hidden])');
    });
    Array.prototype.forEach.call(document.querySelectorAll('.ledger'), function (d) {
      d.hidden = !d.querySelector('.ledger-group:not([hidden])');
    });
    var out = document.getElementById('filter-count');
    if (out) {
      var total = Number(out.dataset.total);
      var noun = total === 1 ? 'run' : 'runs';
      out.textContent = shown === total
        ? 'Showing all ' + total + ' ' + noun
        : 'Showing ' + shown + ' of ' + total + ' ' + noun;
    }
  }
  buttons.forEach(function (b) {
    b.addEventListener('click', function () {
      var group = b.dataset.group;
      state[group] = b.dataset.value;
      buttons.forEach(function (x) {
        if (x.dataset.group === group) x.classList.toggle('active', x === b);
      });
      apply();
    });
  });
  Array.prototype.forEach.call(document.querySelectorAll('.filter-reset'), function (b) {
    b.addEventListener('click', function () {
      state.model = 'all'; state.arm = 'all'; state.loaded = 'all';
      buttons.forEach(function (x) { x.classList.toggle('active', x.dataset.value === 'all'); });
      apply();
    });
  });
  apply();
  window.addEventListener('beforeprint', function () {
    Array.prototype.forEach.call(document.querySelectorAll('details'), function (d) { d.open = true; });
  });
})();
")

(defn- classes
  "Join non-blank class names; accepts strings, nil, and nested collections."
  [& parts]
  (->> parts
       (mapcat #(cond (nil? %) [] (coll? %) % :else [%]))
       (remove #(str/blank? (str %)))
       (map str)
       (str/join " ")))

(defn url-path [path]
  (->> (str/split (str path) #"/" -1)
       (map (fn [part]
              (if (or (empty? part) (= part ".") (= part ".."))
                part
                (-> (java.net.URLEncoder/encode part "UTF-8")
                    (str/replace "+" "%20")))))
       (str/join "/")))

(defn- page-dir [site]
  (or (:page-dir site) (:base site)))

(defn- href [site target]
  (when (:links? site)
    (url-path (fs/relativize (fs/absolutize (page-dir site)) (fs/absolutize target)))))

(defn- a
  ([site target label] (a site target label nil))
  ([site target label attrs]
   (if-let [h (href site target)]
     [:a (merge {:href h} attrs) label]
     label)))

(defn- public? [site] (true? (:public? site)))

(defn- repo-a
  "A link into the public repository. Public pages must not link to a local
  path: the published tree holds no source files and no run artifacts."
  [site path label]
  (if-let [url (:repo-url site)]
    [:a {:href (str url "/blob/main/" path)} label]
    label))

(defn- signed [s]
  (when s (if (str/starts-with? s "-") s (str "+" s))))

(defn- verdict-panel
  "The one-line read of the counts. The per-model table below carries the
  numbers, so the panel only names the verdict, its badges, and the effect."
  [runs]
  (let [v (model/verdict runs)
        tags (model/skill-tags runs)
        {:keys [delta]} (model/effect runs)]
    [:div.verdict-panel
     [:div.vp-head
      [:span.vp-label "Verdict"]
      (for [{:keys [kind label]} tags]
        [:span {:class (classes "tag" kind)} label])]
     [:p.vp-detail (:detail v)
      (when delta
        (str " Effect " (signed delta) " pts (loaded vs no skill)."))
      (when (:provisional? v)
        " Provisional: fewer than three runs per compared arm.")]]))

(defn- run-dir [run]
  (fs/path (:results-dir run) "runs" (:case run)
           (or (:version run) "default") (:condition run) (str (:run run))))

(defn- skill-file [site skill]
  (fs/path (:root site) ".apm" "skills" skill "SKILL.md"))

(defn- case-file [case-def]
  (when (:dir case-def) (fs/path (:dir case-def) "case.edn")))

(defn- readme-file [case-def]
  (when (:dir case-def) (fs/path (:dir case-def) "readme.md")))

(defn- model-name [model]
  (str (or (:label model) (:slug model) "?")))

(defn- model-meta [model]
  (or (:meta model) {}))

(defn- agent-label [site]
  (let [metas (keep model-meta (:models site))
        names (distinct (keep :agent metas))
        versions (distinct (keep :agent-version metas))]
    (str (if (seq names) (str/join " / " names) "?")
         (when (seq versions) (str " " (str/join " / " versions))))))

(defn- meta-date
  "The run time as an ISO string. bench:run stores epoch milliseconds; the
  canned and older reports store an ISO string."
  [at]
  (cond
    (number? at) (str (java.time.Instant/ofEpochMilli (long at)))
    (string? at) at
    :else (str at)))

(defn- dates [site]
  (->> (:models site)
       (keep #(get-in % [:meta :at]))
       (map meta-date)
       (map #(subs % 0 (min 10 (count %))))
       distinct
       sort))

(defn- format-date [iso]
  (try
    (-> (java.time.LocalDate/parse iso)
        (.format (java.time.format.DateTimeFormatter/ofPattern
                  "dd MMM yyyy" java.util.Locale/ENGLISH)))
    (catch Exception _ iso)))

(defn- date-label [site]
  (let [ds (dates site)]
    (if (seq ds) (str/join " / " (map format-date ds)) "")))

(defn- brand-meta
  "The report date and the package version under the sidebar brand, so every
  page carries its provenance without a second metadata strip."
  [site]
  (let [version (:package-version site)
        date (date-label site)]
    (->> [(when version (str "v" version)) date]
         (remove str/blank?)
         (str/join " · "))))

(defn- temperatures [site]
  (->> (:models site)
       (keep model-meta)
       (mapcat #(keep :temperature (:matrix %)))
       distinct
       sort))

(defn- sampling-label [site]
  (let [meta (or (some model-meta (:models site)) {})
        temps (temperatures site)]
    (str "temp " (if (seq temps) (str/join " / " temps) "—")
         " · top-p " (or (:top-p meta) "—")
         " · top-k " (or (:top-k meta) "—"))))

(defn- plural [n singular]
  (str n " " singular (when (not= 1 n) "s")))

(defn- scope-label [site]
  (let [runs (:runs site)
        skills (distinct (keep #(get-in % [:case-def :skill]) runs))
        tasks (distinct (map :case runs))]
    (str (plural (count skills) "skill") " · "
         (plural (count tasks) "task") " · "
         (plural (count runs) "run"))))

(defn- model-chip [model]
  [:span.model-chip {:title (:label model)} (model-name model)])

(defn- meta-strip [site]
  [:div.meta-strip
   [:span [:b "Models"] " "
    [:span.model-chips (map model-chip (:models site))]]
   [:span [:b "Agent"] " " (agent-label site)]
   [:span [:b "Scope"] " " (scope-label site)]
   [:span [:b "Sampling"] " " (sampling-label site)]])

(defn- pct-width [a b]
  (let [p (or (model/pct a b) 0.0)]
    (str (-> (String/format java.util.Locale/ENGLISH "%.1f" (object-array [p]))
             (str/replace #"\.0$" ""))
         "%")))

(defn- stat-cell [claims n & {:keys [timeouts]}]
  (if (zero? n)
    [:span.cell-num.muted "—"]
    (let [cls (cond (= claims n) "ok" (zero? claims) "bad")
          sub (->> [(model/fmt-pct claims n)
                    (when (pos? (or timeouts 0))
                      (str timeouts " timeout" (when (> (or timeouts 0) 1) "s")))]
                   (remove nil?)
                   (str/join " · "))]
      (list [:span {:class (classes "cell-num" cls)} (model/ratio-runs claims n)]
            [:span.cell-sub sub]))))

(defn- loaded-cell [stats]
  (if (zero? (:loaded stats))
    [:span.cell-num.muted "—"]
    (stat-cell (:loaded-claims stats) (:loaded stats)
               :timeouts (:timeouts stats))))

(defn- check-table
  "Which check fails, by arm, over completed runs. A check a case does not
  define is absent from the table rather than a pass. The loaded-only column
  appears only when some completed with-skill run did not read the skill;
  otherwise it repeats the with-skill column."
  [runs]
  (let [stats (model/check-stats runs)
        split? (model/loaded-split? runs)
        arms (cond-> [:control :auto]
               split? (conj :loaded)
               :always (conj :forced))
        heads (cond-> ["Check" "No skill" "With skill"]
                split? (conj "Passed when read")
                :always (conj "With prompt"))]
    (when (seq stats)
      (list
       [:div.subhead "Check pass rate · completed runs"]
       [:div.table-scroll
        [:table.matrix.compact.check-matrix
         [:thead [:tr (for [head heads] [:th head])]]
         [:tbody
          (for [k model/check-order
                :let [row (get stats k)]
                :when row]
            [:tr
             [:td.model (model/check-label k)]
             (for [arm arms
                   :let [s (get row arm)]]
               [:td (if s
                      (stat-cell (:pass s) (:n s))
                      [:span.cell-num.muted "—"])])])]]]))))

(defn- bar [label sub cls claims n]
  [:div.arm-row
   [:div.arm-name label [:span sub]]
   [:div.bar-track
    [:div {:class (classes "bar" cls)
           :style (str "width:" (pct-width claims n))}]]
   [:div.arm-value (model/ratio-runs claims n)
    " " [:span (model/fmt-pct claims n)]]])

(defn- arm-chart
  "Pass rate of the three arms and nothing else: the loaded-only split is a
  discovery metric and lives in its own panel."
  [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        forced (model/stats (model/by-arm (:runs site) :forced))]
    [:div.panel
     [:h3 "Runs passed by arm"]
     [:div.arm-chart
      (bar "No skill" "no skill visible" "control" (:claims control) (:n control))
      (bar "With skill" "agent decides" "auto" (:claims auto) (:n auto))
      (bar "With prompt" "skill injected" "forced" (:claims forced) (:n forced))]
     [:div.how-note "The with-skill bar is what a user actually gets; the "
      "with-prompt bar is the ceiling with the skill guaranteed."]]))

(defn- discovery-panel
  "The trigger metric of the with-skill arm: how often the agent opened
  SKILL.md by itself, and what a pass rate that split produces. Not an arm:
  the arm chart carries the three conditions, this panel carries discovery."
  [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))]
    [:div.panel
     [:h3 "Skill discovery"]
     (if (zero? (:n auto))
       [:span.disc-sub "No with-skill runs: nothing measures discovery."]
       (list
        [:span.disc-num (model/fmt-pct (:loaded auto) (:n auto))]
        [:span.disc-sub (:loaded auto) "/" (:n auto) " "
         (if (= 1 (:n auto)) "with-skill run" "with-skill runs")
         " opened SKILL.md"]
        (when (pos? (:loaded auto))
          [:div.disc-rows
           [:div [:span "passed when read"]
            [:b (model/ratio-runs (:loaded-claims auto) (:loaded auto)) " · "
             (model/fmt-pct (:loaded-claims auto) (:loaded auto))]]
           (when (pos? (:unloaded auto))
             [:div [:span "passed when not read"]
              [:b (model/ratio-runs (:unloaded-claims auto) (:unloaded auto)) " · "
               (model/fmt-pct (:unloaded-claims auto) (:unloaded auto))]])])))]))

(defn- finding [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        delta (model/points (:claims auto) (:n auto)
                            (:claims control) (:n control))]
    [:div.finding
     [:div.f-label "Finding"]
     [:div.finding-body
      [:div.finding-lines
       [:p "Without the skill, "
        (model/ratio-runs (:claims control) (:n control)) " passed ("
        (model/fmt-pct (:claims control) (:n control)) ")"]
       [:p "With the skill available, "
        (model/ratio-runs (:claims auto) (:n auto)) " passed ("
        (model/fmt-pct (:claims auto) (:n auto)) ")"]
       [:p "Difference: "
        (if delta (str (signed delta) " points") "—")]]
      [:p.table-note "Every ratio in this report counts agent runs, not tasks. "
       "x/y runs means x of the y runs in that arm passed; a run passes when "
       "every check the task defines passes."]]]))

(defn- teaser-rate
  "A count with its run denominator and percentage, or an em dash with no runs."
  [claims n]
  (if (zero? n)
    "—"
    (str (model/ratio-runs claims n) " · " (model/fmt-pct claims n))))

(defn- read-rate [loaded n]
  (if (zero? n)
    "—"
    (str loaded "/" n " with-skill runs · " (model/fmt-pct loaded n))))

(defn- skill-cards
  "One card per skill: the verdict, the discovery rate with its bar, and the
  three arms. The per-model split lives in the model comparison table and on
  the skill page."
  [site]
  [:div.skill-teasers
   (for [skill (:skills site)
         :let [runs (filter #(= skill (get-in % [:case-def :skill]))
                            (:runs site))
               cases (filter #(= skill (:skill %)) (:ordered-cases site))
               models (distinct (keep :model-slug runs))
               auto (model/stats (model/by-arm runs :auto))
               control (model/stats (model/by-arm runs :control))
               forced (model/stats (model/by-arm runs :forced))
               v (model/verdict runs)
               tags (cond-> [(model/verdict-tag v)]
                      (:provisional? v)
                      (conj {:kind "warn" :label "provisional"}))
               body (list
                     [:div.teaser-top [:h3 skill]
                      [:span.runs
                       (str (plural (count cases) "task") " · "
                            (plural (count runs) "run")
                            (when (> (count models) 1)
                              (str " · " (count models) " models")))]]
                     [:div.teaser-verdict
                      (for [{:keys [kind label]} tags]
                        [:span {:class (classes "tag" kind)} label])]
                     [:p (get-in site [:descriptions skill] "")]
                     [:div.teaser-stat
                      [:span "Opened SKILL.md"]
                      [:b (read-rate (:loaded auto) (:n auto))]]
                     [:div.mini-track
                      [:div.mini-bar
                       {:style (str "width:" (pct-width (:loaded auto) (:n auto)))}]]
                     [:div.teaser-arms
                      [:div [:span.a-label "No skill"]
                       [:b (teaser-rate (:claims control) (:n control))]]
                      [:div [:span.a-label "With skill"]
                       [:b (teaser-rate (:claims auto) (:n auto))]]
                      [:div [:span.a-label "With prompt"]
                       [:b (teaser-rate (:claims forced) (:n forced))]]])]]
     (a site (fs/path (:base site) "skills" (str skill ".html"))
        body {:class "skill-teaser"}))])

(defn- model-comparison [site]
  (let [rows (for [m (:models site)
                   :let [runs (filter #(= (:slug m) (:model-slug %)) (:runs site))
                         auto (model/stats (model/by-arm runs :auto))
                         control (model/stats (model/by-arm runs :control))
                         forced (model/stats (model/by-arm runs :forced))
                         target (fs/path (:dir m) "index.html")]]
               [:tr
                (if (or (public? site)
                        (= (str (:base site)) (str (:dir m))))
                  [:td.model (model-name m)]
                  [:td.model (a site target (model-name m))])
                [:td (stat-cell (:claims control) (:n control)
                                :timeouts (:timeouts control))]
                [:td (stat-cell (:claims auto) (:n auto)
                                :timeouts (:timeouts auto))]
                [:td (stat-cell (:claims forced) (:n forced)
                                :timeouts (:timeouts forced))]])]
    (list
     [:div.section-head {:style "margin-top:2.4rem"}
      [:div.eyebrow "Models"] [:h2 "Models at a glance"]
      [:p.section-desc "Counts are runs passed / runs attempted in each arm."]]
     [:div.table-scroll
      [:table.matrix
       [:thead
        [:tr [:th "Model"] [:th "No skill"] [:th "With skill"]
         [:th "With prompt"]]]
       [:tbody rows]]])))

(defn- skill-header [site skill runs]
  (let [title (if (public? site)
                (repo-a site (str ".apm/skills/" skill "/SKILL.md") skill)
                (a site (skill-file site skill) skill
                   {:title "The skill under test"}))
        cases (filter #(= skill (:skill %)) (:ordered-cases site))
        models (distinct (keep :model-slug runs))]
    [:header.hero
     [:div.eyebrow "Skill · " (plural (count cases) "task") " · "
      (plural (count runs) "run")
      (when (> (count models) 1) (str " · " (count models) " models"))
      (when-not (:combined? site)
        (str " · " (model-name (first (:models site)))))]
     [:h1 title]
     [:p.lede (get-in site [:descriptions skill] "")]
     (when (public? site)
       [:div.install-line
        [:code (str "apm install " (or (:repo-slug site) "just-sultanov/clojure-skills")
                    (when-let [v (:package-version site)] (str "#v" v))
                    " --skill " skill " --target agent-skills")]])]))

(defn- verdict-cell [runs]
  (let [v (model/verdict runs)
        tag (model/verdict-tag v)]
    [:td
     [:span {:class (classes "tag" (:kind tag))} (:label tag)]
     (when (:provisional? v)
       [:span.cell-sub "provisional"])]))

(defn- per-model-table [site _skill runs]
  (let [models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))
        split? (model/loaded-split? runs)]
    [:div.table-scroll
     [:table.matrix
      [:thead
       [:tr [:th "Model"] [:th "Verdict"] [:th "No skill"] [:th "With skill"]
        (when split? [:th "Passed when read"])
        [:th "With prompt"]]]
      [:tbody
       (for [m models
             :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)
                   auto (model/stats (model/by-arm mrs :auto))
                   control (model/stats (model/by-arm mrs :control))
                   forced (model/stats (model/by-arm mrs :forced))]]
         [:tr
          [:td.model (model-name m)]
          (verdict-cell mrs)
          [:td (stat-cell (:claims control) (:n control)
                          :timeouts (:timeouts control))]
          [:td (stat-cell (:claims auto) (:n auto)
                          :timeouts (:timeouts auto))]
          (when split? [:td (loaded-cell auto)])
          [:td (stat-cell (:claims forced) (:n forced)
                          :timeouts (:timeouts forced))]])]]]))

(defn- checks-chips [case-def]
  (let [use (get-in case-def [:code :use])
        avoid (get-in case-def [:code :avoid])
        answer (get-in case-def [:answer :any])]
    [:div.checks
     (when (:behavior case-def)
       [:span.check-chip [:b "behavior"] " "
        (str/join " / " (map #(str/join " " %) (:behavior case-def)))])
     (for [[rule spec] use]
       [:span.check-chip [:b "gate"] " " [:code rule] " ≥ "
        (or (:min-version spec) "?")])
     (when (seq avoid)
       [:span.check-chip [:b "style"] " " (count avoid)
        " anti-pattern rules"])
     (when (seq answer)
       [:span.check-chip [:b "answer"] " /"
        (str/join " | " answer) "/"])
     (when (seq (:files case-def))
       [:span.check-chip [:b "files"] " "
        (str/join ", " (:files case-def))])]))

(defn- versions-of [case-def runs]
  (let [declared (vec (or (seq (:versions case-def)) ["default"]))
        extra (->> runs
                   (map #(or (:version %) "default"))
                   distinct
                   (remove (set declared))
                   sort)]
    (vec (concat declared extra))))

(defn- task-matrix [_site runs models]
  (let [split? (model/loaded-split? runs)]
    [:div.table-scroll
     [:table.matrix
      [:thead
       [:tr [:th "Model"] [:th "Verdict"] [:th "No skill"] [:th "With skill"]
        (when split? [:th "Passed when read"])
        [:th "With prompt"]]]
      [:tbody
       (for [m models
             :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
             :when (seq mrs)
             :let [auto (model/stats (model/by-arm mrs :auto))
                   control (model/stats (model/by-arm mrs :control))
                   forced (model/stats (model/by-arm mrs :forced))]]
         [:tr
          [:td.model (model-name m)]
          (verdict-cell mrs)
          [:td (stat-cell (:claims control) (:n control)
                          :timeouts (:timeouts control))]
          [:td (stat-cell (:claims auto) (:n auto)
                          :timeouts (:timeouts auto))]
          (when split? [:td (loaded-cell auto)])
          [:td (stat-cell (:claims forced) (:n forced)
                          :timeouts (:timeouts forced))]])]]]))

(defn- version-matrix [_site case-def runs models]
  (let [versions (versions-of case-def runs)
        split? (model/loaded-split? runs)]
    (when (> (count versions) 1)
      (list
       [:div.subhead "By version"]
       [:div.table-scroll
        [:table.matrix.compact
         [:thead
          [:tr [:th "Model"] [:th "Version"] [:th "No skill"] [:th "With skill"]
           (when split? [:th "Passed when read"])
           [:th "With prompt"]]]
         [:tbody
          (for [m models
                v versions
                :let [mrs (filter #(and (= (:slug m) (:model-slug %))
                                        (= v (or (:version %) "default")))
                                  runs)]
                :when (seq mrs)
                :let [auto (model/stats (model/by-arm mrs :auto))
                      control (model/stats (model/by-arm mrs :control))
                      forced (model/stats (model/by-arm mrs :forced))]]
            [:tr
             [:td.model (model-name m)]
             [:td.mono-cell v]
             [:td (stat-cell (:claims control) (:n control)
                             :timeouts (:timeouts control))]
             [:td (stat-cell (:claims auto) (:n auto)
                             :timeouts (:timeouts auto))]
             (when split? [:td (loaded-cell auto)])
             [:td (stat-cell (:claims forced) (:n forced)
                             :timeouts (:timeouts forced))]])]]]))))

(defn- gate-arm-cell
  "One arm's gate counts as a single self-describing cell: `N used`, `N
  below gate` (highlighted), or an em dash when the arm never touched the
  form. A row where no arm touched it carries no gate evidence and is
  dropped."
  [arm]
  (let [parts (->> [(when (pos? (:used arm))
                      (str (:used arm) " used"))
                    (when (pos? (:illegal arm))
                      [:span {:class (classes "mono-cell" "bad-cell")}
                       (str (:illegal arm) " below gate")])]
                   (remove nil?))]
    (if (seq parts)
      (interpose " · " parts)
      [:span.cell-num.muted "—"])))

(defn- gate-row-empty?
  [{:keys [control auto forced]}]
  (every? (fn [arm] (and (zero? (:used arm)) (zero? (:illegal arm))))
          [control auto forced]))

(defn- gate-table [case-def runs]
  (let [rows (remove gate-row-empty?
                     (model/gate-stats runs case-def (versions-of case-def runs)))]
    (when (seq rows)
      (list
       [:div.subhead "Gate by version"]
       [:p.table-note "used = the form appears; below gate = it appears on a "
        "version older than the rule allows."]
       [:div.table-scroll
        [:table.matrix.compact
         [:thead
          [:tr [:th "Rule"] [:th "Version"] [:th "No skill"] [:th "With skill"]
           [:th "With prompt"]]]
         [:tbody
          (for [{:keys [rule version control auto forced]} rows]
            [:tr
             [:td.mono-cell rule]
             [:td.mono-cell version]
             [:td.mono-cell (gate-arm-cell control)]
             [:td.mono-cell (gate-arm-cell auto)]
             [:td.mono-cell (gate-arm-cell forced)]])]]]))))

(defn- reading-of [case-def]
  (or (:reading case-def)
      (let [labels (cond-> []
                     (:behavior case-def) (conj "the behavior command")
                     (seq (get-in case-def [:code :use])) (conj "the version gate")
                     (:answer case-def) (conj "the answer regex")
                     (seq (get-in case-def [:code :avoid])) (conj "no style violations")
                     (seq (:files case-def)) (conj "unchanged files"))]
        (cond
          (empty? labels) "A pass needs every check the task defines."
          (= 1 (count labels)) (str "A pass needs " (first labels) ".")
          :else (str "A pass needs " (str/join ", " (butlast labels))
                     " and " (last labels) ".")))))

(defn- task-reading [case-def]
  [:div.task-reading
   [:b "Reading"] " "
   (h2/raw (md/inline->html (reading-of case-def)))])

(defn- vignette
  "Optional presentation block from the case's :vignette: the same prompt
  across versions, with the reference snippets that satisfy each one. Not a
  check and never an agent answer."
  [case-def]
  (when-let [{:keys [title description snippets]} (:vignette case-def)]
    (when (seq snippets)
      (let [dir (:dir case-def)]
        [:section.section {:id "vignette"}
         [:div.section-head
          [:div.eyebrow "Version gate"]
          [:h2 title]
          [:p.section-desc description]]
         [:div.vignette-grid
          (for [{:keys [version caption file]} snippets
                :let [path (fs/path dir "fixture" file)]]
            [:div.vignette-card
             [:div.v-label version]
             [:p.v-caption caption]
             [:pre [:code (if (fs/exists? path) (slurp (str path)) "")]]])]]))))

(defn- diff-summary [diff]
  (when-let [{:keys [files added removed]} (model/diff-stats diff)]
    (str (count files) " file" (when (not= 1 (count files)) "s")
         " · +" added " −" removed)))

(defn- diff-html [diff]
  (when-not (str/blank? diff)
    (let [lines (for [line (str/split-lines diff)]
                  (let [cls (cond
                              (or (str/starts-with? line "+++")
                                  (str/starts-with? line "---")
                                  (str/starts-with? line "diff ")) "meta"
                              (str/starts-with? line "+") "add"
                              (str/starts-with? line "-") "del"
                              (str/starts-with? line "@@") "hunk")]
                    (if cls
                      [:span {:class cls} line]
                      line)))]
      [:details.diff-wrap
       [:summary "Diff" (when-let [s (diff-summary diff)] (str " · " s))]
       [:pre.diff (interpose "\n" lines)]])))

(defn- claim-label [run]
  (let [outcome (get-in run [:score :outcome])]
    (cond
      (= "completed" outcome)
      (cond
        (true? (:claim run)) ["ok" "PASS"]
        (false? (:claim run)) ["bad" "FAIL"]
        :else ["warn" "—"])

      (= "timeout" outcome) ["warn" "TIMEOUT"]
      (= "error" outcome) ["warn" "ERROR"]
      :else ["warn" (str/upper-case (str (or outcome "?")))])))

(defn- ledger-row [site run]
  (let [[claim-cls claim-text] (claim-label run)
        read (cond
               (= :control (:arm run)) ["off" "—"]
               (= :forced (:arm run)) ["on" "injected"]
               (:loaded run) ["on" "read"]
               :else ["off" "not read"])
        dir (run-dir run)
        run-link (if (public? site)
                   (str (:run run))
                   (a site (fs/path dir "answer.md") (str (:run run))))]
    [:tr.run-row
     {:data-model (:model-slug run)
      :data-arm (name (:arm run))
      :data-loaded (if (:loaded run) "yes" "no")}
     [:td.run-no run-link]
     [:td [:span {:class (classes "arm-badge sm" (name (:arm run)))}
           (model/arm-label (:arm run))]]
     [:td {:class (classes "read-cell" (first read))}
      [:span {:class (classes "dot" (when (= "on" (first read)) "on"))}]
      (second read)]
     [:td [:span {:class (classes "claim" claim-cls)} claim-text]]
     [:td
      (for [check (:checks run)]
        [:span {:class (classes "chk" (if (:ok check) "ok" "bad"))
                :title (str (name (:name check)) ": "
                            (if (:ok check) "pass" "fail") " — "
                            (:detail check))}
         (:label check)])]
     [:td (or (diff-html (:diff run))
              [:span.cell-num.muted "—"])]
     (when-not (public? site)
       [:td.answer-excerpt
        (if (str/blank? (str (:answer run)))
          "—"
          (model/plain-excerpt (:answer run)))])
     (when-not (public? site)
       [:td.run-links
        (a site (fs/path dir "answer.md") "answer") " "
        (a site (fs/path dir "diff.patch") "diff") " "
        (a site (fs/path dir "score.json") "score")])]))

(defn- ledger
  [site case-def runs models help?]
  (let [versions (versions-of case-def runs)
        groups (for [m models
                     :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
                     :when (seq mrs)
                     v versions
                     :let [vrs (filter #(= v (or (:version %) "default")) mrs)]
                     :when (seq vrs)]
                 [m v vrs])]
    [:details.ledger {:open true}
     [:summary "All " (plural (count runs) "run")]
     (when help?
       [:p.ledger-help
        "Checks: " [:span.chk.legend "B"] " behavior · "
        [:span.chk.legend "G"] " gate · "
        [:span.chk.legend "A"] " answer · "
        [:span.chk.legend "S"] " style · "
        [:span.chk.legend "F"] " files. Green = pass, red = fail. Diff opens "
        "the model's fixture edits."])
     (for [[m v vrs] groups
           :let [ordered (sort-by (juxt #(case (:arm %)
                                           :control 0 :auto 1 :forced 2 3)
                                        :run)
                                  vrs)]]
       [:details.ledger-group
        [:summary (model-name m) " · " v " · " (plural (count vrs) "run")]
        [:div.table-scroll
         [:table.runs
          [:thead
           [:tr [:th "#"] [:th "Arm"] [:th "Read"] [:th "Result"]
            [:th "Checks"] [:th "Diff"]
            (when-not (public? site) [:th "Answer"])
            (when-not (public? site) [:th.run-links "Artifacts"])]]
          [:tbody (map #(ledger-row site %) ordered)]]]])]))

(defn- task-card [site case-def runs]
  (let [models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))
        auto (model/stats (model/by-arm runs :auto))
        control (model/stats (model/by-arm runs :control))
        forced (model/stats (model/by-arm runs :forced))
        v (model/verdict runs)
        tags (cond-> [(model/verdict-tag v)]
               (:provisional? v)
               (conj {:kind "warn" :label "provisional"}))
        versions (versions-of case-def runs)
        href (fs/path (:base site) "skills" (:skill case-def)
                      (str (:name case-def) ".html"))]
    (a site href
       (list
        [:div.task-card-head
         [:h3 (:name case-def)]
         [:span.task-card-meta (str (plural (count versions) "version") " · "
                                    (plural (count runs) "run"))]]
        [:p.task-card-claim (:claim case-def)]
        [:div.task-card-verdicts
         (for [{:keys [kind label]} tags]
           [:span {:class (classes "tag" kind)} label])
         (for [m models
               :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
               :when (seq mrs)
               :let [mv (model/verdict mrs)]]
           [:span.task-verdict
            [:b (model-name m)] " " (:label mv)
            (when (:provisional? mv) " · provisional")])]
        [:div.task-card-stats
         [:div [:span.a-label "No skill"]
          [:b (teaser-rate (:claims control) (:n control))]]
         [:div.with-skill [:span.a-label "With skill"]
          [:b (teaser-rate (:claims auto) (:n auto))]]
         [:div [:span.a-label "With prompt"]
          [:b (teaser-rate (:claims forced) (:n forced))]]])
       {:class "task-card"})))

(defn- task-cards [site skill]
  (let [cases (filter #(= skill (:skill %)) (:ordered-cases site))]
    [:div.task-cards
     (for [case-def cases
           :let [runs (filter #(and (= skill (get-in % [:case-def :skill]))
                                    (= (:name case-def) (:case %)))
                              (:runs site))]
           :when (seq runs)]
       (task-card site case-def runs))]))

(defn- task-source-links [site case-def]
  (let [case-path (str "bench/scenarios/" (:skill case-def) "/"
                       (:name case-def) "/case.edn")
        readme-path (str "bench/scenarios/" (:skill case-def) "/"
                         (:name case-def) "/readme.md")]
    [:span
     (if (public? site)
       (list (repo-a site case-path "case.edn") " · "
             (repo-a site readme-path "readme.md"))
       (list (a site (case-file case-def) "case.edn") " · "
             (a site (readme-file case-def) "readme.md")))]))

(defn- task-header [site skill case-def runs models]
  (let [versions (versions-of case-def runs)
        rerun? (contains? (model/rerun-cases models) (:name case-def))
        skill-page (a site (fs/path (:base site) "skills" (str skill ".html"))
                      skill)]
    [:header.hero
     [:div.eyebrow
      skill-page " · task · " (plural (count runs) "run")
      (when (> (count models) 1) (str " · " (count models) " models"))
      (when-not (:combined? site)
        (str " · " (model-name (first (:models site)))))]
     [:h1 (:name case-def)]
     [:p.lede (:claim case-def)]
     (task-reading case-def)
     (when rerun?
       [:div.task-tags
        [:span {:class (classes "tag" "warn")
                :title "One or more cells on this page were rerun; see Method & caveats."}
         "includes reruns"]])
     [:div.meta-strip
      [:span [:b "Versions"] " "
       (if (seq (:versions case-def))
         (str/join " / " versions)
         "single fixture")]
      [:span [:b "Models"] " "
       [:span.model-chips (map model-chip models)]]
      [:span [:b "Runs"] " " (plural (count runs) "run")]
      [:span [:b "Source"] " " (task-source-links site case-def)]]]))

(defn- task-section [site case-def runs models]
  [:section.section {:id "results"}
   [:div.subhead "Task prompt"]
   [:div.prompt
    [:div.p-body (h2/raw (md/->html (:prompt case-def)))]]
   (checks-chips case-def)
   (vignette case-def)
   [:div.subhead "By model"]
   (task-matrix site runs models)
   [:p.table-note "Every ratio counts runs, not tasks. " [:b "With skill"]
    " counts every run where the skill was available; " [:b "Passed when read"]
    " appears only when some runs did not open " [:code "SKILL.md"]
    " and counts only the runs that did."]
   (version-matrix site case-def runs models)
   (gate-table case-def runs)
   (check-table runs)
   (ledger site case-def runs models true)])

(defn- brand [site overview]
  (let [content (list [:span.brand-mark]
                      [:span [:b "Clojure skills"] [:span "benchmark"]])]
    (if (:links? site)
      [:a.brand {:href overview} content]
      [:span.brand content])))

(defn- sidebar [site opts]
  (let [page (:page opts)
        current (:skill opts)
        current-task (:task opts)
        base (:base site)
        task-runs (when (and current current-task)
                    (filter #(and (= current (get-in % [:case-def :skill]))
                                  (= current-task (:case %)))
                            (:runs site)))
        overview-href (href site (fs/path base "index.html"))
        method-href (if (= page :overview)
                      "#method"
                      (str overview-href "#method"))
        show-tasks? (contains? #{:skill :task} page)
        skills (:skills site)
        models (:models site)
        model-links (when (and (:combined? site)
                               (not (public? site))
                               (= page :overview))
                      (for [m models
                            :let [target (fs/path (:dir m) "index.html")]
                            :when (not= (str (:dir m)) (str base))]
                        (a site target (model-name m))))]
    [:aside.sidebar
     [:div.brand-wrap
      (brand site overview-href)
      (when-let [m (brand-meta site)]
        [:div.brand-meta m])]
     [:div.nav
      [:div.nav-title "Report"]
      (if (:links? site)
        [:a {:href overview-href} "Overview"]
        [:span "Overview"])
      (for [s skills
            :let [active? (= s current)]]
        (list
         (a site (fs/path base "skills" (str s ".html")) s
            {:class (when active? "active")})
         (when (and show-tasks? active?)
           (for [c (filter #(= s (:skill %)) (:ordered-cases site))]
             (a site (fs/path base "skills" s (str (:name c) ".html"))
                (:name c)
                {:class (classes "sub" (when (= (:name c) current-task) "active"))})))))
      (when (seq model-links)
        (list
         [:div.nav-title "Model reports"]
         model-links))
      (if (:links? site)
        [:a {:href method-href} "Method & caveats"]
        [:span "Method & caveats"])]
     (when (= page :task)
       [:details.filter-panel {:open true}
        [:summary.filter-head "Filters"]
        (when (and (:combined? site)
                   (> (count (distinct (map :model-slug task-runs))) 1))
          (list
           [:div.filter-label "Model"]
           [:div.filter-group
            [:button.filter-btn.active {:data-group "model" :data-value "all"} "All"]
            (for [m models
                  :when (some #(= (:slug m) (:model-slug %)) task-runs)]
              [:button.filter-btn {:data-group "model" :data-value (:slug m)}
               (model-name m)])]))
        [:div.filter-label "Arm"]
        [:div.filter-group
         [:button.filter-btn.active {:data-group "arm" :data-value "all"} "Any arm"]
         [:button.filter-btn {:data-group "arm" :data-value "auto"} "With skill"]
         [:button.filter-btn {:data-group "arm" :data-value "forced"} "With prompt"]
         [:button.filter-btn {:data-group "arm" :data-value "control"} "No skill"]]
        [:div.filter-label "Read state"]
        [:div.filter-group
         [:button.filter-btn.active {:data-group "loaded" :data-value "all"}
          "Any read state"]
         [:button.filter-btn {:data-group "loaded" :data-value "yes"} "Read"]
         [:button.filter-btn {:data-group "loaded" :data-value "no"} "Not read"]]
        [:div#filter-count.filter-count
         {:data-total (count task-runs)}
         "Showing all " (plural (count task-runs) "run")]
        [:button.filter-reset "Reset filters"]])
     (when (:combined-dir site)
       [:div.nav-foot
        (a site (fs/path (:combined-dir site) "index.html") "Combined")])]))

(defn- footer [site]
  (let [models (:models site)
        rel (str (fs/relativize (fs/absolutize (:root site))
                                (fs/absolutize (:base site))))
        source (if (str/starts-with? rel "..") "the results tree" rel)
        page (:page site)]
    [:footer.footer
     [:span (if (public? site)
              "Public report — counts, verdicts, and fixture diffs; raw answers, transcripts, and event logs stay local"
              (str "Generated from " source))]
     (if (public? site)
       [:span (repo-a site "README.md" "clojure-skills")]
       [:span
        (if (:combined? site)
          (interpose " · "
                     (for [m models
                           :let [target (fs/path (:dir m) "index.html")]
                           :when (not= (str (:dir m)) (str (:base site)))]
                       (a site target (model-name m))))
          (list
           (when (= :task page)
             (list (a site (fs/path (:base site) "skills"
                                    (str (:skill site) ".html"))
                      "Skill page")
                   " · "))
           (when (#{:skill :task} page)
             (a site (fs/path (:base site) "index.html") "Overview"))))
        (when (and (not (:combined? site)) (:combined-dir site))
          (list " · " (a site (fs/path (:combined-dir site) "index.html") "Combined")))])]))

(defn- page [site opts & content]
  (str "<!DOCTYPE html>\n"
       (h2/html
        [:html {:lang "en"}
         [:head
          [:meta {:charset "utf-8"}]
          [:meta {:name "viewport"
                  :content "width=device-width, initial-scale=1"}]
          [:title (:title opts)]
          [:style (h2/raw css)]]
         [:body
          [:div.shell
           (sidebar site opts)
           [:main {:class (when (= :task (:page opts)) "task-page")} content]]
          [:script (h2/raw script)]]])
       "\n"))

(defn- overview-header [site]
  (let [combined? (:combined? site)
        model (first (:models site))]
    [:header.hero
     [:div.eyebrow
      (if combined?
        "Benchmark report · trigger & effect"
        (str "Model report · " (:label model)))]
     [:h1 (if combined?
            "Did the skill load — and did it help?"
            "One model, every skill, every task")]
     [:p.lede
      (if (public? site)
        (list "A public report for choosing a skill: does the agent find it without "
              "being told, and does the result change when it does?")
        (if combined?
          (list "A skill only helps if the agent finds it. Each task runs in three arms: "
                [:strong "No skill"] " (no skill visible), "
                [:strong "With skill"] " (the skill is available and the agent decides), and "
                [:strong "With prompt"] " (the skill is injected). Every count is an agent "
                "run, not a task; open a task page for its prompt, checks, and full ledger.")
          (str "The same report as the combined page, filtered to one model. It answers "
               "a narrower question: with this model, where did a skill load by itself, "
               "and what changed when it did?")))]
     (meta-strip site)]))

(defn- method-section [site]
  (let [metas (keep model-meta (:models site))
        revisions (distinct (keep :harness-commit metas))
        concurrency (distinct (keep :concurrency metas))
        top-p (distinct (keep :top-p metas))
        top-k (distinct (keep :top-k metas))
        measured-at (some-> (->> metas (keep :at) (sort-by str) first) meta-date)
        provenance (when (seq revisions)
                     (str "Harness commit "
                          (str/join ", " (map #(subs % 0 (min 10 (count %))) revisions))
                          (when measured-at
                            (str " on " (subs (str measured-at) 0 (min 10 (count (str measured-at))))))
                          " · concurrency "
                          (if (seq concurrency) (str/join ", " concurrency) "—")
                          " · top-p "
                          (if (seq top-p) (str/join " / " top-p) "—")
                          " · top-k "
                          (if (seq top-k) (str/join " / " top-k) "—")
                          "."))
        dirty (for [m (:models site)
                    :when (get-in m [:meta :dirty])]
                (model-name m))
        rerun-cells (vec (mapcat model/rerun-cells (:models site)))
        per-cell (->> (:ordered-cases site) (keep :runs) distinct sort)
        temps (->> (:ordered-cases site) (keep :temperature) distinct sort)
        sample (if (seq per-cell)
                 (str (str/join " / " per-cell) " runs per cell at temperature "
                      (if (seq temps) (str/join " / " temps) "—")
                      ": evidence, not a significance test — read the counts, "
                      "not a single percentage.")
                 "Small samples are evidence, not a significance test.")
        limits (cond-> [sample]
                 (seq rerun-cells)
                 (conj (str "Later reruns replaced "
                            (plural (count rerun-cells) "cell")
                            " after the original matrix. meta.json records each "
                            "rerun's selector, cells, and harness revision. A "
                            "partial rerun selected after seeing outcomes is a "
                            "new sample, not a replacement for one attempt per "
                            "run; compare it only with the same selection policy."))

                 (> (count revisions) 1)
                 (conj (str "Results cross " (count revisions)
                            " harness revisions; they are not averaged silently."))

                 (seq dirty)
                 (conj (str "The " (str/join ", " dirty)
                            " tree was dirty at run time; its numbers describe that "
                            "working tree, not a tag.")))]
    [:section#method.section
     [:div.section-head
      [:div.eyebrow "Method"]
      [:h2 "How to read the numbers"]
      [:p.section-desc "The report is an evidence table, not a leaderboard."]]
     [:div.method-grid
      [:div.panel
       [:h3 "Arms"]
       [:ul
        [:li [:b "No skill"] " — no skill is visible. It answers “what would the model do anyway?”"]
        [:li [:b "With skill"] " — the skill is installed; the agent decides whether to open it. "
         "This is the experience a user gets."]
        [:li [:b "With prompt"] " — the skill body is injected, so loading is guaranteed. "
         "It is the ceiling for “the skill was read”."]]]
      [:div.panel
       [:h3 "Skill and task pages"]
       [:ul.how-list
        [:li [:b "Start with a skill page."] " It carries the verdict and one card "
         "per task; every card opens a task page."]
        [:li [:b "Read the task page."] " It holds the prompt, the checks, the "
         "per-model and per-version counts, and the full ledger."]
        [:li [:b "Read the read column."] " " [:b "With skill"] " counts every "
         "run where the skill was available; " [:b "Passed when read"] " appears "
         "only when some runs did not open " [:code "SKILL.md"] "."]
        [:li [:b "Open the ledger."]
         (if (public? site)
           " Every run is listed with its arm, read state, failed checks, and the diff it produced."
           " Every run is listed with its arm, read state, failed checks, the diff it produced, an answer excerpt, and links to the raw artifacts.")]]]
      [:div.panel
       [:h3 "Counting runs"]
       [:p "Every ratio counts agent runs, not tasks: " [:code "x/y runs"] " means "
        "x of the y runs in that arm passed. A run passes when it completes and "
        "every check the task defines passes: behavior, gate, answer, style, files. "
        "A timeout is a failed attempt, not a wrong answer, and it stays in the "
        "denominator."]
       [:p {:style "margin-top:.5rem"} "When some with-skill runs did not read the "
        "skill, a task page adds the loaded-only column, because that is where the "
        "body had a chance to act."]]
      [:div.panel
       [:h3 "How to read this report"]
       [:p "Every ratio carries its n: " [:code "x/y runs"] " means x of the y "
        "agent runs in that arm. A 3-run cell is a sample, not a rate; decision-grade "
        "trigger evidence needs the r10 sample. " [:b "Passed when read"] " compares "
        "runs that happened to open the skill with runs that did not; the groups were "
        "not randomized, so it is an association, not proof that reading caused the "
        "pass. The with-prompt arm is the body evidence: the skill is injected, so a "
        "failed check there is a body gap."]
       [:p {:style "margin-top:.5rem"} "The r10 trigger sample is in "
        (repo-a site "bench/triggers.md" "bench/triggers.md") "."]
       [:p {:style "margin-top:.5rem"} "The forced-arm review is in "
        (repo-a site "bench/forced-review.md" "bench/forced-review.md") "."]]
      (when provenance
        [:div.panel
         [:h3 "Provenance"]
         [:p provenance]])
      [:div.panel
       [:h3 "Limits"]
       [:ul (for [line limits] [:li line])]]]
     (when-not (public? site)
       [:div.source-links
        [:b "Run metadata"]
        [:ul {:style "margin:.3rem 0 0 1rem;padding:0"}
         (for [m (:models site)
               :let [meta (model-meta m)
                     rev (str (or (:harness-commit meta) "?"))]]
           [:li (:label m) ": "
            (a site (fs/path (:dir m) "meta.json")
               (str (:slug m) "/meta.json"))
            " · harness " (subs rev 0 (min 10 (count rev)))
            (when (:dirty meta) " · dirty tree")])]])]))

(defn render-overview
  "The overview page for a site: combined, or one model."
  [site]
  (let [site (assoc site :page :overview :page-dir (:base site))
        combined? (:combined? site)
        model (first (:models site))
        title (if combined?
                "Clojure skills benchmark"
                (str (model-name model) " — Clojure skills benchmark"))]
    (page site {:page :overview :title title}
          (overview-header site)
          [:section.section {:id "overview"}
           (finding site)
           [:div.overview-grid (arm-chart site) (discovery-panel site)]
           [:div.section-head {:style "margin-top:2.4rem"}
            [:div.eyebrow "Skills"]
            [:h2 "Skills at a glance"]]
           (skill-cards site)
           (when combined? (model-comparison site))]
          (method-section site)
          (footer site))))

(defn render-skill
  "One skill page: verdict, per-model summary, and one card per task. The
  detailed matrices and ledger live on the task pages."
  [site skill]
  (let [site (assoc site :page :skill :skill skill
                    :page-dir (fs/path (:base site) "skills"))
        runs (filter #(= skill (get-in % [:case-def :skill])) (:runs site))]
    (page site {:page :skill
                :skill skill
                :title (if (:combined? site)
                         (str skill " — Clojure skills benchmark")
                         (str skill " — " (model-name (first (:models site)))
                              " — Clojure skills benchmark"))}
          (skill-header site skill runs)
          (verdict-panel runs)
          (per-model-table site skill runs)
          [:section.section {:id "tasks"}
           [:div.section-head
            [:div.eyebrow "Coverage"]
            [:h2 "Tasks"]
            [:p.section-desc "Each card opens the task page with its prompt, "
             "checks, per-version counts, and full run ledger."]]
           (task-cards site skill)]
          (footer site))))

(defn render-task
  "One task page: prompt, checks, per-model and per-version counts, gate and
  check tables, and the run ledger for this task."
  [site skill case-def]
  (let [site (assoc site :page :task :skill skill :task (:name case-def)
                    :page-dir (fs/path (:base site) "skills" skill))
        runs (filter #(and (= skill (get-in % [:case-def :skill]))
                           (= (:name case-def) (:case %)))
                     (:runs site))
        models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))]
    (page site {:page :task
                :skill skill
                :task (:name case-def)
                :title (if (:combined? site)
                         (str (:name case-def) " — " skill
                              " — Clojure skills benchmark")
                         (str (:name case-def) " — " skill " — "
                              (model-name (first (:models site)))
                              " — Clojure skills benchmark"))}
          (task-header site skill case-def runs models)
          (task-section site case-def runs models)
          (footer site))))
