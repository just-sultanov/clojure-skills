(ns bench.report.html
  "Self-contained HTML pages for the benchmark: a combined or per-model
  overview and one skill page per skill. The Markdown summary in
  bench.report uses the same representative runs and counts."
  (:require [babashka.fs :as fs]
            [bench.report.markdown :as md]
            [bench.report.model :as model]
            [clojure.string :as str]))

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
  grid-template-columns: 250px minmax(0, 1fr);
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
.brand {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  color: var(--ink);
  margin-bottom: 2rem;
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
  letter-spacing: 0.04em;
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
  gap: 0.45rem 1.2rem;
  margin-top: 1.6rem;
  font-family: var(--font-mono);
  font-size: 0.66rem;
  color: var(--soft);
}
.meta-strip b { color: var(--ink); font-weight: 500; }
.meta-strip .model-chip {
  border: 1px solid var(--rule-strong);
  padding: 0.18rem 0.45rem;
  border-radius: 3px;
  color: var(--ink);
}
.section { padding: 3.2rem 0 0; }
.section-head { margin-bottom: 1.4rem; }
h2 { font-family: var(--font-serif); font-size: 2.1rem; letter-spacing: -0.02em; }
h3 { font-size: 1.15rem; letter-spacing: -0.01em; }
.section-desc { color: var(--muted); max-width: 70ch; margin-top: 0.6rem; }

.finding {
  display: flex;
  align-items: baseline;
  gap: 1rem;
  border-top: 1px solid var(--rule-strong);
  border-bottom: 1px solid var(--rule);
  padding: 1.1rem 0;
  margin-top: 1.5rem;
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
.finding p {
  font-family: var(--font-serif);
  font-size: 1.32rem;
  line-height: 1.35;
  letter-spacing: -0.01em;
  color: var(--ink);
  max-width: 74ch;
}
.finding b { font-weight: 500; color: var(--accent); }
.kpis {
  display: grid;
  grid-template-columns: 1.1fr 1fr 0.9fr 1fr;
  gap: 1px;
  background: var(--rule);
  border: 1px solid var(--rule);
  margin: 2rem 0 1.4rem;
}
.kpi { background: var(--card); padding: 1.05rem 1rem 0.95rem; }
.kpi .label {
  font-family: var(--font-mono);
  font-size: 0.58rem;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--soft);
  display: block;
  margin-bottom: 0.35rem;
}
.kpi .num {
  font-family: var(--font-serif);
  font-size: 2.05rem;
  line-height: 1;
  display: block;
}
.kpi .num small { font-family: var(--font-sans); font-size: 0.78rem; color: var(--soft); font-style: normal; }
.kpi .sub { font-size: 0.68rem; color: var(--soft); margin-top: 0.35rem; display: block; }
.kpi.accent { background: var(--accent-tint); }

.overview-grid {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 1rem;
  margin-top: 1rem;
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
.arm-name span { display: block; font-family: var(--font-mono); font-size: 0.56rem; color: var(--soft); letter-spacing: 0.05em; }
.bar-track { height: 15px; background: var(--paper-2); border-radius: 2px; overflow: hidden; }
.bar { height: 100%; background: var(--muted); border-radius: 2px; }
.bar.control { background: #9aa3b2; }
.bar.auto { background: var(--muted); }
.bar.loaded { background: var(--accent); }
.bar.forced { background: var(--ink); }
.arm-value { font-family: var(--font-mono); font-size: 0.66rem; color: var(--ink); text-align: right; white-space: nowrap; }
.arm-value span { display: block; color: var(--soft); font-size: 0.56rem; }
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
.teaser-stat { display: flex; justify-content: space-between; align-items: baseline; font-family: var(--font-mono); font-size: 0.64rem; color: var(--soft); }
.teaser-stat b { color: var(--ink); font-weight: 500; }
.mini-track { height: 7px; background: var(--paper-2); border-radius: 2px; margin: 0.35rem 0 0.6rem; overflow: hidden; }
.mini-bar { height: 100%; background: var(--accent); }
.teaser-foot { font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); display: flex; justify-content: space-between; gap: 0.6rem; }

.skill-section { border-top: 1px solid var(--rule-strong); margin-top: 3.5rem; padding-top: 2.2rem; }
.skill-head { display: grid; grid-template-columns: 1fr auto; gap: 1.2rem; align-items: start; }
.skill-head h2 { margin-bottom: 0.5rem; }
.skill-head .desc { color: var(--muted); font-size: 0.86rem; max-width: 68ch; }
.skill-links { display: flex; flex-wrap: wrap; gap: 0.45rem; margin-top: 0.8rem; font-family: var(--font-mono); font-size: 0.62rem; }
.skill-links a { border-bottom: 1px solid rgba(46,90,168,0.3); }
.tags { display: flex; flex-wrap: wrap; gap: 0.35rem; justify-content: flex-end; max-width: 11rem; }
.tag {
  font-family: var(--font-mono);
  font-size: 0.58rem;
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

.matrix { width: 100%; border-collapse: collapse; margin-top: 1.1rem; font-size: 0.78rem; }
.matrix th {
  text-align: left;
  font-family: var(--font-mono);
  font-size: 0.57rem;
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
.cell-num { font-family: var(--font-mono); font-size: 0.78rem; color: var(--ink); white-space: nowrap; }
.cell-sub { display: block; font-family: var(--font-mono); font-size: 0.55rem; color: var(--soft); white-space: nowrap; margin-top: 0.12rem; }
.cell-num.ok { color: var(--ok); }
.cell-num.bad { color: var(--bad); }
.cell-num.muted { color: var(--soft); }
.mono-cell { font-family: var(--font-mono); font-size: 0.7rem; color: var(--muted); white-space: nowrap; }
.subhead { font-family: var(--font-mono); font-size: 0.58rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); margin-top: 1.5rem; }
.matrix.compact td { padding: 0.4rem 0.5rem; }
.matrix.compact th { padding-bottom: 0.35rem; }

.trigger-map {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1rem 1.1rem;
  margin-top: 1.1rem;
}
.tm-title { font-family: var(--font-mono); font-size: 0.58rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); margin-bottom: 0.55rem; }
.tm-row { display: grid; grid-template-columns: 11.5rem repeat(var(--versions), 1fr); gap: 0.5rem; align-items: center; padding: 0.28rem 0; border-top: 1px solid var(--rule); }
.tm-row.head { border-top: 0; padding-top: 0; }
.tm-row .m { font-size: 0.72rem; color: var(--muted); }
.tm-row.head .m { font-family: var(--font-mono); font-size: 0.56rem; letter-spacing: 0.1em; text-transform: uppercase; color: var(--soft); }
.tm-cell { font-family: var(--font-mono); font-size: 0.58rem; color: var(--soft); }
.dot { display: inline-block; width: 9px; height: 9px; border-radius: 50%; border: 1px solid var(--rule-strong); margin-right: 3px; vertical-align: -1px; }
.dot.on { background: var(--ink); border-color: var(--ink); }
.tm-legend { display: flex; gap: 1rem; margin-top: 0.65rem; font-family: var(--font-mono); font-size: 0.56rem; color: var(--soft); }
.tm-legend .dot { margin-right: 4px; }

.note {
  border-left: 2px solid var(--accent);
  background: var(--accent-tint);
  padding: 0.8rem 1rem;
  margin-top: 1.1rem;
  font-size: 0.8rem;
  color: var(--muted);
}
.note b { color: var(--ink); }
.note .reading { font-family: var(--font-serif); font-style: italic; font-size: 0.94rem; color: var(--ink); }

.task-section { margin-top: 2.8rem; padding-top: 1.9rem; border-top: 1px solid var(--rule-strong); }
.task-head { display: flex; justify-content: space-between; align-items: baseline; gap: 1rem; }
.task-head h3 { font-family: var(--font-serif); font-size: 1.7rem; }
.task-meta { font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); text-align: right; white-space: nowrap; }
.claim { color: var(--muted); font-size: 0.85rem; margin-top: 0.35rem; max-width: 74ch; }
.prompt {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1rem 1.1rem;
  margin-top: 1rem;
}
.prompt .p-label { font-family: var(--font-mono); font-size: 0.56rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); margin-bottom: 0.45rem; }
.prompt .p-body { font-size: 0.82rem; color: var(--ink); }
.prompt .p-body p { margin: 0; }
.checks { display: flex; flex-wrap: wrap; gap: 0.4rem; margin-top: 0.8rem; }
.check-chip {
  font-family: var(--font-mono);
  font-size: 0.58rem;
  color: var(--muted);
  border: 1px solid var(--rule);
  border-radius: 3px;
  padding: 0.18rem 0.42rem;
  background: var(--card);
}
.check-chip b { color: var(--ink); font-weight: 500; }

.model-block { margin-top: 1.5rem; }
.model-block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 1rem;
  padding-bottom: 0.45rem;
  border-bottom: 1px solid var(--rule-strong);
}
.model-block-head .m-name { font-weight: 600; font-size: 0.82rem; }
.model-block-head .m-stat { font-family: var(--font-mono); font-size: 0.6rem; color: var(--soft); }
.answer-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(245px, 1fr));
  gap: 0.8rem;
  margin-top: 0.8rem;
}
.answer-card {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 0.9rem;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.answer-card.notread { border-color: rgba(166,58,46,0.35); }
.answer-card.read { border-color: rgba(47,111,78,0.35); }
.ac-head { display: flex; flex-wrap: wrap; align-items: center; gap: 0.3rem; margin-bottom: 0.45rem; }
.ac-run { font-family: var(--font-mono); font-size: 0.58rem; color: var(--soft); margin-left: auto; white-space: nowrap; }
.arm-badge {
  font-family: var(--font-mono);
  font-size: 0.56rem;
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
.load-badge {
  font-family: var(--font-mono);
  font-size: 0.54rem;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  border-radius: 2px;
  padding: 0.12rem 0.3rem;
}
.load-badge.read { color: var(--ok); background: var(--ok-tint); }
.load-badge.notread { color: var(--bad); background: var(--bad-tint); }
.load-badge.injected { color: var(--link); background: rgba(46,90,168,0.08); }
.load-badge.none { color: var(--soft); background: var(--paper-2); }
.ac-result { display: flex; flex-wrap: wrap; align-items: baseline; gap: 0.4rem; margin-bottom: 0.55rem; }
.verdict { font-family: var(--font-mono); font-size: 0.62rem; font-weight: 500; letter-spacing: 0.05em; text-transform: uppercase; }
.verdict.pass { color: var(--ok); }
.verdict.fail { color: var(--bad); }
.verdict.timeout, .verdict.error { color: var(--warn); }
.ac-failed { font-size: 0.62rem; color: var(--bad); }
.answer-body {
  font-size: 0.76rem;
  line-height: 1.5;
  color: var(--ink);
  max-height: 17rem;
  overflow: auto;
  border-top: 1px solid var(--rule);
  padding-top: 0.55rem;
}
.answer-body > :first-child { margin-top: 0; }
.answer-body h1, .answer-body h2, .answer-body h3, .answer-body h4 {
  font-family: var(--font-sans);
  font-size: 0.82rem;
  margin: 0.65rem 0 0.25rem;
}
.answer-body p { margin: 0.35rem 0; }
.answer-body ul, .answer-body ol { margin: 0.35rem 0 0.35rem 1.1rem; padding: 0; }
.answer-body li { margin: 0.1rem 0; }
.answer-body pre {
  background: var(--paper);
  border: 1px solid var(--rule);
  border-radius: 3px;
  padding: 0.5rem;
  overflow: auto;
  font-size: 0.68rem;
  line-height: 1.4;
}
.answer-body table { border-collapse: collapse; font-size: 0.66rem; margin: 0.4rem 0; }
.answer-body th, .answer-body td { border: 1px solid var(--rule); padding: 0.2rem 0.35rem; }
.answer-body blockquote { border-left: 2px solid var(--rule-strong); margin: 0.4rem 0; padding-left: 0.6rem; color: var(--muted); }
.answer-body .sourceCode { margin: 0.4rem 0; }
.answer-body .sourceCode pre { margin: 0; }
.empty-answer { color: var(--soft); font-size: 0.72rem; font-style: italic; padding: 0.5rem 0; }
.ac-foot { margin-top: auto; padding-top: 0.55rem; border-top: 1px solid var(--rule); font-family: var(--font-mono); font-size: 0.56rem; display: flex; flex-wrap: wrap; gap: 0.45rem; }
.ac-foot a { color: var(--link); }
.diff-wrap { margin-top: 0.55rem; }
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
  font-size: 0.64rem;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--muted);
  padding: 0.5rem 0;
}
.ledger > summary:hover { color: var(--ink); }
.ledger-help { font-family: var(--font-mono); font-size: 0.56rem; color: var(--soft); margin-bottom: 0.65rem; }
.ledger-group { margin-top: 0.65rem; border-top: 1px solid var(--rule); }
.ledger-group > summary {
  cursor: pointer;
  padding: 0.42rem 0;
  font-family: var(--font-mono);
  font-size: 0.62rem;
  color: var(--muted);
}
.ledger-group > summary:hover { color: var(--ink); }
.table-scroll { overflow-x: auto; }
.runs { width: 100%; border-collapse: collapse; font-size: 0.7rem; }
.runs th {
  text-align: left;
  font-family: var(--font-mono);
  font-size: 0.52rem;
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
.runs .run-links { font-family: var(--font-mono); font-size: 0.56rem; white-space: nowrap; }
.runs .run-links a { margin-right: 0.3rem; }
.outcome { font-family: var(--font-mono); font-size: 0.56rem; color: var(--soft); display: block; }
.claim { font-family: var(--font-mono); font-size: 0.56rem; letter-spacing: 0.04em; text-transform: uppercase; }
.claim.ok { color: var(--ok); }
.claim.bad { color: var(--bad); }
.claim.warn { color: var(--warn); }
.chk {
  display: inline-block;
  min-width: 1.25rem;
  text-align: center;
  font-family: var(--font-mono);
  font-size: 0.54rem;
  border-radius: 2px;
  padding: 0.06rem 0.22rem;
  margin-right: 0.12rem;
}
.chk.ok { color: var(--ok); background: var(--ok-tint); }
.chk.bad { color: var(--bad); background: var(--bad-tint); }
.read-cell { font-family: var(--font-mono); font-size: 0.56rem; white-space: nowrap; }
.read-cell .dot { width: 7px; height: 7px; margin-right: 3px; }
.read-cell.on { color: var(--ok); }
.read-cell.off { color: var(--soft); }

.method-grid { display: grid; grid-template-columns: 1.05fr 1fr 1.1fr; gap: 1rem; margin-top: 1.2rem; }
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
  .kpis { grid-template-columns: 1fr 1fr; }
  .overview-grid, .method-grid { grid-template-columns: 1fr; }
  .skill-teasers { grid-template-columns: 1fr; }
  .skill-head { grid-template-columns: 1fr; }
  .tags { justify-content: flex-start; max-width: none; }
  main { max-width: none; }
}
@media (max-width: 620px) {
  .kpis { grid-template-columns: 1fr; }
  .arm-row { grid-template-columns: 6.5rem 1fr 4.6rem; }
  .tm-row { grid-template-columns: 7.5rem repeat(var(--versions), 1fr); }
  .task-head { display: block; }
  .task-meta { text-align: left; margin-top: 0.4rem; }
  .runs .answer-excerpt { display: none; }
}
@media print {
  .sidebar, .ac-foot, .ledger > summary, .run-links, .runs th:last-child, .runs td:last-child { display: none; }
  .shell { display: block; padding: 0; max-width: none; }
  .table-scroll { overflow: visible; }
  .answer-body { max-height: none; overflow: visible; }
  .section, .skill-section, .task-section { break-inside: auto; }
  .panel, .note, .prompt, .trigger-map, .matrix { break-inside: avoid; }
  details[open] > summary { display: none; }
  a { color: var(--ink); text-decoration: none; }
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
    if (out) out.textContent = shown + ' runs shown';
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

(defn- esc [value] (md/escape-html (or value "")))

(defn- attr [value] (esc value))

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
  ([site target label] (a site target label ""))
  ([site target label attrs]
   (if-let [h (href site target)]
     (str "<a href=\"" (attr h) "\"" attrs ">" label "</a>")
     label)))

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
  (let [label (str (or (:label model) (:slug model) "?"))]
    (if-let [i (str/last-index-of label "/")]
      (subs label (inc i))
      label)))

(defn- model-meta [model]
  (or (:meta model) {}))

(defn- agent-label [site]
  (let [metas (keep model-meta (:models site))
        names (distinct (keep :agent metas))
        versions (distinct (keep :agent-version metas))]
    (str (if (seq names) (str/join " / " names) "?")
         (when (seq versions) (str " " (str/join " / " versions))))))

(defn- dates [site]
  (->> (:models site)
       (keep #(get-in % [:meta :at]))
       (map #(subs (str %) 0 (min 10 (count (str %)))))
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

(defn- scope-label [site]
  (let [runs (:runs site)
        skills (distinct (keep #(get-in % [:case-def :skill]) runs))
        tasks (distinct (map :case runs))]
    (str (count skills) " skills · " (count tasks) " tasks · " (count runs) " runs")))

(defn- model-chip [model]
  (str "<span class=\"model-chip\" title=\"" (attr (:label model)) "\">"
       (esc (model-name model)) "</span>"))

(defn- meta-strip [site]
  (str "<div class=\"meta-strip\">"
       "<span><b>Models</b> "
       (apply str (map model-chip (:models site)))
       "</span>"
       "<span><b>Agent</b> " (esc (agent-label site)) "</span>"
       "<span><b>Scope</b> " (esc (scope-label site)) "</span>"
       "<span><b>Sampling</b> " (esc (sampling-label site)) "</span>"
       "<span><b>Date</b> " (esc (date-label site)) "</span>"
       "</div>"))

(defn- pct-width [a b]
  (let [p (or (model/pct a b) 0.0)]
    (str (-> (String/format java.util.Locale/ENGLISH "%.1f" (object-array [p]))
             (str/replace #"\.0$" ""))
         "%")))

(defn- stat-cell [claims n & {:keys [loaded timeouts]}]
  (if (zero? n)
    "<span class=\"cell-num muted\">—</span>"
    (let [cls (cond (= claims n) "ok" (zero? claims) "bad" :else "")
          sub (->> [(when (and loaded (pos? loaded)) (str loaded " loaded"))
                    (model/fmt-pct claims n)
                    (when (pos? (or timeouts 0))
                      (str timeouts " timeout" (when (> (or timeouts 0) 1) "s")))]
                   (remove nil?)
                   (str/join " · "))]
      (str "<span class=\"cell-num " cls "\">" (model/frac claims n) "</span>"
           "<span class=\"cell-sub\">" (esc sub) "</span>"))))

(defn- loaded-cell [stats]
  (if (zero? (:loaded stats))
    "<span class=\"cell-num muted\">—</span>"
    (stat-cell (:loaded-claims stats) (:loaded stats)
               :loaded (:loaded stats)
               :timeouts (:timeouts stats))))

(defn- bar [label sub cls claims n]
  (str "<div class=\"arm-row\">"
       "<div class=\"arm-name\">" (esc label) "<span>" (esc sub) "</span></div>"
       "<div class=\"bar-track\"><div class=\"bar " (esc cls) "\" style=\"width:"
       (pct-width claims n) "\"></div></div>"
       "<div class=\"arm-value\">" (model/frac claims n)
       " <span>" (model/fmt-pct claims n) "</span></div>"
       "</div>"))

(defn- arm-chart [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        forced (model/stats (model/by-arm (:runs site) :forced))
        note (cond
               (and (pos? (:n forced))
                    (< (or (model/pct (:claims forced) (:n forced)) 0)
                       (or (model/pct (:loaded-claims auto) (:loaded auto)) 0)))
               "Forced trails the loaded arm because a forced run can still miss the body."

               (< (:loaded auto) (:n auto))
               "The loaded bar is where the skill works; the auto bar is what a user actually gets."

               :else "The loaded bar is where the skill works; the control bar is what the model does without it.")]
    (str "<div class=\"panel\">"
         "<h3>Pass rate by arm</h3>"
         "<div class=\"arm-chart\">"
         (bar "Control" "no skill" "control" (:claims control) (:n control))
         (bar "Auto" "skill available" "auto" (:claims auto) (:n auto))
         (bar "Auto, loaded" "read event seen" "loaded"
              (:loaded-claims auto) (:loaded auto))
         (bar "Forced" "injected" "forced" (:claims forced) (:n forced))
         "</div>"
         "<div class=\"how-note\">" (esc note) "</div>"
         "<div class=\"ledger-help\" style=\"margin-top:.55rem\">"
         "Each bar uses its own denominator; the count and percentage sit to the right."
         "</div></div>")))

(defn- kpis [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        forced (model/stats (model/by-arm (:runs site) :forced))]
    (str "<div class=\"kpis\">"
         "<div class=\"kpi accent\"><span class=\"label\">Auto-loaded</span>"
         "<span class=\"num\">" (model/fmt-pct (:loaded auto) (:n auto)) "</span>"
         "<span class=\"sub\">" (:loaded auto) "/" (:n auto)
         " automatic runs opened SKILL.md</span></div>"
         "<div class=\"kpi\"><span class=\"label\">Passed when loaded</span>"
         "<span class=\"num\">" (model/fmt-pct (:loaded-claims auto) (:loaded auto))
         "<small> (" (model/frac (:loaded-claims auto) (:loaded auto)) ")</small></span>"
         "<span class=\"sub\">every task check passed</span></div>"
         "<div class=\"kpi\"><span class=\"label\">Control passed</span>"
         "<span class=\"num\">" (model/fmt-pct (:claims control) (:n control))
         "<small> (" (model/frac (:claims control) (:n control)) ")</small></span>"
         "<span class=\"sub\">no skill at all</span></div>"
         "<div class=\"kpi\"><span class=\"label\">Forced passed</span>"
         "<span class=\"num\">" (model/fmt-pct (:claims forced) (:n forced))
         "<small> (" (model/frac (:claims forced) (:n forced)) ")</small></span>"
         "<span class=\"sub\">skill injected into the prompt</span></div>"
         "</div>")))

(defn- finding [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))]
    (str "<div class=\"finding\">"
         "<div class=\"f-label\">Finding</div>"
         "<p>Auto-loaded, the skills passed <b>"
         (model/frac (:loaded-claims auto) (:loaded auto)) "</b> runs ("
         (model/fmt-pct (:loaded-claims auto) (:loaded auto))
         "). Without a skill, <b>" (model/frac (:claims control) (:n control))
         "</b> passed (" (model/fmt-pct (:claims control) (:n control))
         "). Only " (model/frac (:loaded auto) (:n auto))
         " automatic attempts (" (model/fmt-pct (:loaded auto) (:n auto))
         ") opened one.</p></div>")))

(defn- how-to-read []
  (str "<div class=\"panel\"><h3>How to read one task</h3>"
       "<ul class=\"how-list\">"
       "<li><b>Read the dots.</b> One dot is one run. A filled dot means the agent opened "
       "<code>SKILL.md</code>; an empty one means it did not.</li>"
       "<li><b>Read the answer cards.</b> They put one run from each arm side by side, "
       "so the difference is visible without opening a transcript.</li>"
       "<li><b>Read the ledger.</b> Every run is listed with its read state, outcome, "
       "failed checks, and the raw artifacts.</li></ul>"
       "<div class=\"how-note\">Pass means every check the task defines passed. "
       "A timeout is a failed attempt, not a wrong answer.</div></div>"))

(defn- skill-cards [site]
  (let [skills (:skills site)]
    (str "<div class=\"skill-teasers\">"
         (apply str
                (for [skill skills
                      :let [runs (filter #(= skill (get-in % [:case-def :skill]))
                                         (:runs site))
                            auto (model/stats (model/by-arm runs :auto))
                            control (model/stats (model/by-arm runs :control))
                            forced (model/stats (model/by-arm runs :forced))
                            per-model (for [m (:models site)
                                            :let [ms (model/stats
                                                      (model/by-arm
                                                       (filter #(= (:slug m) (:model-slug %)) runs)
                                                       :auto))]
                                            :when (pos? (:n ms))]
                                        (str (esc (model-name m)) " "
                                             (model/frac (:loaded ms) (:n ms))))
                            body (str "<div class=\"teaser-top\"><h3>" (esc skill) "</h3>"
                                      "<span class=\"runs\">" (count runs) " runs</span></div>"
                                      "<p>" (esc (get-in site [:descriptions skill] "")) "</p>"
                                      "<div class=\"teaser-stat\"><span>Auto-loaded</span><b>"
                                      (model/frac (:loaded auto) (:n auto)) " · "
                                      (model/fmt-pct (:loaded auto) (:n auto)) "</b></div>"
                                      "<div class=\"mini-track\"><div class=\"mini-bar\" style=\"width:"
                                      (pct-width (:loaded auto) (:n auto)) "\"></div></div>"
                                      "<div class=\"teaser-foot\"><span>"
                                      (esc (str/join " · " per-model)) "</span><span>control "
                                      (model/fmt-pct (:claims control) (:n control)) " · forced "
                                      (model/fmt-pct (:claims forced) (:n forced)) "</span></div>")]]
                  (a site (fs/path (:base site) "skills" (str skill ".html"))
                     body " class=\"skill-teaser\"")))
         "</div>")))

(defn- model-comparison [site]
  (str "<div class=\"section-head\" style=\"margin-top:2.4rem\">"
       "<div class=\"eyebrow\">Models</div><h2>One row per model</h2></div>"
       "<table class=\"matrix\"><thead><tr><th>Model</th><th>Auto-loaded</th>"
       "<th>Pass when loaded</th><th>Control</th><th>Forced</th></tr></thead><tbody>"
       (apply str
              (for [m (:models site)
                    :let [runs (filter #(= (:slug m) (:model-slug %)) (:runs site))
                          auto (model/stats (model/by-arm runs :auto))
                          control (model/stats (model/by-arm runs :control))
                          forced (model/stats (model/by-arm runs :forced))
                          target (fs/path (:dir m) "index.html")
                          label (str "<td class=\"model\">" (esc (model-name m)) "</td>")]]
                (str "<tr>"
                     (if (= (str (:base site)) (str (:dir m)))
                       label
                       (str "<td class=\"model\">"
                            (a site target (esc (model-name m))) "</td>"))
                     "<td>" (stat-cell (:loaded auto) (:n auto)) "</td>"
                     "<td>" (loaded-cell auto) "</td>"
                     "<td>" (stat-cell (:claims control) (:n control)
                                       :timeouts (:timeouts control)) "</td>"
                     "<td>" (stat-cell (:claims forced) (:n forced)
                                       :timeouts (:timeouts forced)) "</td>"
                     "</tr>")))
       "</tbody></table>"))

(defn- skill-header [site skill runs]
  (let [cases (filter #(= skill (:skill %)) (:ordered-cases site))
        models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))
        tags (model/skill-tags runs)]
    (str "<header class=\"hero\">"
         "<div class=\"eyebrow\">Skill · " (count runs) " runs"
         (when-not (:combined? site)
           (str " · " (esc (model-name (first (:models site))))))
         "</div>"
         "<h1>" (esc skill) "</h1>"
         "<p class=\"lede\">" (esc (get-in site [:descriptions skill] "")) "</p>"
         "<div class=\"skill-links\">"
         (a site (skill-file site skill) "SKILL.md" " title=\"The skill under test\"")
         " · "
         (a site (fs/path (:base site) "index.html") "Overview")
         (when (and (:combined? site) (:combined-dir site))
           (str " · " (a site (fs/path (:combined-dir site) "index.html") "Combined overview")))
         (when (and (not (:combined? site)) (:combined-dir site))
           (str " · " (a site (fs/path (:combined-dir site) "skills" (str skill ".html"))
                         "Combined skill page")))
         (when (seq models)
           (str " · "
                (str/join " · "
                          (for [m models
                                :let [target (fs/path (:dir m) "skills" (str skill ".html"))]]
                            (a site target (str (esc (model-name m)) " skill page"))))))
         (when (seq cases)
           (str " · "
                (str/join " · "
                          (for [c cases
                                :let [target (str "#task-" (:name c))]]
                            (if (:links? site)
                              (str "<a href=\"" (attr target) "\">"
                                   (esc (:name c)) "</a>")
                              (esc (:name c)))))))
         "</div>"
         "<div class=\"tags\">"
         (apply str (for [{:keys [kind label]} tags]
                      (str "<span class=\"tag " (esc kind) "\">" (esc label) "</span>")))
         "</div></header>")))

(defn- per-model-table [site _skill runs]
  (let [models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))]
    (str "<div class=\"table-scroll\"><table class=\"matrix\"><thead><tr><th>Model</th>"
         "<th>Auto-loaded</th><th>Pass when loaded</th><th>Control</th><th>Forced</th>"
         "</tr></thead><tbody>"
         (apply str
                (for [m models
                      :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)
                            auto (model/stats (model/by-arm mrs :auto))
                            control (model/stats (model/by-arm mrs :control))
                            forced (model/stats (model/by-arm mrs :forced))]]
                  (str "<tr><td class=\"model\">" (esc (model-name m)) "</td>"
                       "<td>" (stat-cell (:loaded auto) (:n auto)) "</td>"
                       "<td>" (loaded-cell auto) "</td>"
                       "<td>" (stat-cell (:claims control) (:n control)
                                         :timeouts (:timeouts control)) "</td>"
                       "<td>" (stat-cell (:claims forced) (:n forced)
                                         :timeouts (:timeouts forced)) "</td>"
                       "</tr>")))
         "</tbody></table>")))

(defn- skill-reading [_site _skill runs]
  (let [auto (model/stats (model/by-arm runs :auto))
        control (model/stats (model/by-arm runs :control))
        forced (model/stats (model/by-arm runs :forced))
        extra (cond
                (zero? (:loaded auto))
                " No automatic run loaded it."

                (and (= (:loaded-claims auto) (:loaded auto))
                     (< (:loaded auto) (:n auto)))
                " The body looks strong: every run that read it passed. The intermittent part is discovery."

                (< (:loaded-claims auto) (:loaded auto))
                " Some loaded runs still missed a check.")]
    (str "<div class=\"note\"><div class=\"reading\">"
         "The automatic arm read the skill in <b>" (:loaded auto) "/" (:n auto)
         "</b> attempts (" (model/fmt-pct (:loaded auto) (:n auto)) "). "
         "When it read it, <b>" (:loaded-claims auto) "/" (:loaded auto)
         "</b> runs passed (" (model/fmt-pct (:loaded-claims auto) (:loaded auto)) "). "
         "The control passed " (model/fmt-pct (:claims control) (:n control))
         "; the forced arm passed " (model/fmt-pct (:claims forced) (:n forced)) "."
         (esc extra) "</div></div>")))

(defn- checks-chips [case-def]
  (let [use (get-in case-def [:code :use])
        avoid (get-in case-def [:code :avoid])
        answer (get-in case-def [:answer :any])]
    (str "<div class=\"checks\">"
         (when (:behavior case-def)
           (str "<span class=\"check-chip\"><b>behavior</b> "
                (esc (str/join " / " (map #(str/join " " %) (:behavior case-def))))
                "</span>"))
         (apply str
                (for [[rule spec] use]
                  (str "<span class=\"check-chip\"><b>gate</b> <code>"
                       (esc rule) "</code> ≥ " (esc (or (:min-version spec) "?"))
                       "</span>")))
         (when (seq avoid)
           (str "<span class=\"check-chip\"><b>style</b> " (count avoid)
                " anti-pattern rules</span>"))
         (when (seq answer)
           (str "<span class=\"check-chip\"><b>answer</b> /"
                (esc (str/join " | " answer)) "/</span>"))
         (when (seq (:files case-def))
           (str "<span class=\"check-chip\"><b>files</b> "
                (esc (str/join ", " (:files case-def))) "</span>"))
         "</div>")))

(defn- versions-of [case-def runs]
  (let [declared (vec (or (seq (:versions case-def)) ["default"]))
        extra (->> runs
                   (map #(or (:version %) "default"))
                   distinct
                   (remove (set declared))
                   sort)]
    (vec (concat declared extra))))

(defn- trigger-map [_site case-def runs models]
  (let [versions (versions-of case-def runs)]
    (str "<div class=\"trigger-map\" style=\"--versions:" (count versions) "\">"
         "<div class=\"tm-title\">Did the skill load by itself?</div>"
         "<div class=\"tm-row head\"><div class=\"m\">Model</div>"
         (apply str (for [v versions]
                      (str "<div class=\"m\">" (esc v) "</div>")))
         "</div>"
         (apply str
                (for [m models
                      :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
                      :when (seq mrs)]
                  (str "<div class=\"tm-row\"><div class=\"m\">"
                       (esc (model-name m)) "</div>"
                       (apply str
                              (for [v versions
                                    :let [vr (sort-by :run
                                                      (filter #(and (= :auto (:arm %))
                                                                    (= v (or (:version %) "default")))
                                                              mrs))]]
                                (if (empty? vr)
                                  "<div class=\"tm-cell\">—</div>"
                                  (str "<div class=\"tm-cell\">"
                                       (apply str
                                              (for [r vr
                                                    :let [title (str (model-name m) " · " v
                                                                     " · run " (:run r) " · "
                                                                     (if (:loaded r) "read" "not read"))]]
                                                (str "<span class=\"dot"
                                                     (when (:loaded r) " on")
                                                     "\" title=\"" (attr title) "\"></span>")))
                                       " <span>" (count (filter :loaded vr)) "/"
                                       (count vr) "</span></div>"))))
                       "</div>")))
         "<div class=\"tm-legend\"><span><span class=\"dot on\"></span> read SKILL.md</span>"
         "<span><span class=\"dot\"></span> not read</span></div></div>")))

(defn- task-matrix [_site runs models]
  (str "<div class=\"table-scroll\"><table class=\"matrix\"><thead><tr><th>Model</th>"
       "<th>Auto-loaded</th><th>Control</th><th>Auto (all)</th><th>Auto, loaded only</th>"
       "<th>Forced</th></tr></thead><tbody>"
       (apply str
              (for [m models
                    :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
                    :when (seq mrs)
                    :let [auto (model/stats (model/by-arm mrs :auto))
                          control (model/stats (model/by-arm mrs :control))
                          forced (model/stats (model/by-arm mrs :forced))]]
                (str "<tr><td class=\"model\">" (esc (model-name m)) "</td>"
                     "<td>" (stat-cell (:loaded auto) (:n auto)) "</td>"
                     "<td>" (stat-cell (:claims control) (:n control)
                                       :timeouts (:timeouts control)) "</td>"
                     "<td>" (stat-cell (:claims auto) (:n auto)
                                       :timeouts (:timeouts auto)) "</td>"
                     "<td>" (loaded-cell auto) "</td>"
                     "<td>" (stat-cell (:claims forced) (:n forced)
                                       :timeouts (:timeouts forced)) "</td>"
                     "</tr>")))
       "</tbody></table>"))

(defn- version-matrix [_site case-def runs models]
  (let [versions (versions-of case-def runs)]
    (when (> (count versions) 1)
      (str "<div class=\"subhead\">By version</div>"
           "<div class=\"table-scroll\"><table class=\"matrix compact\"><thead><tr>"
           "<th>Model</th><th>Version</th><th>Control</th><th>Auto (all)</th>"
           "<th>Auto, loaded only</th><th>Forced</th></tr></thead><tbody>"
           (apply str
                  (for [m models
                        v versions
                        :let [mrs (filter #(and (= (:slug m) (:model-slug %))
                                                (= v (or (:version %) "default")))
                                          runs)]
                        :when (seq mrs)
                        :let [auto (model/stats (model/by-arm mrs :auto))
                              control (model/stats (model/by-arm mrs :control))
                              forced (model/stats (model/by-arm mrs :forced))]]
                    (str "<tr><td class=\"model\">" (esc (model-name m)) "</td>"
                         "<td class=\"mono-cell\">" (esc v) "</td>"
                         "<td>" (stat-cell (:claims control) (:n control)
                                           :timeouts (:timeouts control)) "</td>"
                         "<td>" (stat-cell (:claims auto) (:n auto)
                                           :timeouts (:timeouts auto)) "</td>"
                         "<td>" (loaded-cell auto) "</td>"
                         "<td>" (stat-cell (:claims forced) (:n forced)
                                           :timeouts (:timeouts forced)) "</td>"
                         "</tr>")))
           "</tbody></table>"))))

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

(defn- task-note [_site case-def runs models]
  (let [diagnosis (for [m models
                        :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
                        :when (seq mrs)]
                    (model/diagnosis (model-name m) mrs (:name case-def)
                                     (versions-of case-def runs)))]
    (str "<div class=\"note\"><div class=\"reading\"><b>What to look for.</b> "
         (md/inline->html (reading-of case-def)) "</div>"
         "<div style=\"margin-top:.45rem\">" (esc (str/join " " diagnosis)) "</div>"
         "</div>")))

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
                      (str "<span class=\"" cls "\">" (esc line) "</span>")
                      (esc line))))]
      (str "<details class=\"diff-wrap\"><summary>Diff</summary>"
           "<pre class=\"diff\">" (str/join "\n" lines) "</pre></details>"))))

(defn- verdict [run]
  (let [outcome (get-in run [:score :outcome])]
    (cond
      (= "completed" outcome)
      (cond
        (true? (:claim run)) ["pass" "PASS"]
        (false? (:claim run)) ["fail" "FAIL"]
        :else ["muted" "—"])

      (= "timeout" outcome) ["timeout" "TIMEOUT"]
      (= "error" outcome) ["error" "ERROR"]
      :else [(or outcome "fail") (str/upper-case (str (or outcome "fail")))])))

(defn- answer-card [site run]
  (if-not run
    ""
    (let [[cls label] (verdict run)
          failed (when (seq (:failed run))
                   (str "<span class=\"ac-failed\">missed "
                        (esc (str/join ", " (map name (:failed run)))) "</span>"))
          card (cond
                 (:loaded run) "read"
                 (= :auto (:arm run)) "notread"
                 :else "")
          dir (run-dir run)
          artifact (fn [file label*]
                     (a site (fs/path dir file) label*))]
      (str "<article class=\"answer-card " card "\">"
           "<div class=\"ac-head\">"
           "<span class=\"arm-badge " (name (:arm run)) "\">"
           (esc (model/arm-label (:arm run))) "</span>"
           (cond
             (= :control (:arm run)) "<span class=\"load-badge none\">no skill</span>"
             (= :forced (:arm run)) "<span class=\"load-badge injected\">injected</span>"
             (:loaded run) "<span class=\"load-badge read\">read SKILL.md</span>"
             :else "<span class=\"load-badge notread\">not read</span>")
           "<span class=\"ac-run\">run " (:run run) " · "
           (esc (or (:version run) "default")) "</span></div>"
           "<div class=\"ac-result\"><span class=\"verdict " cls "\">" label "</span>"
           failed "</div>"
           (if (str/blank? (str (:answer run)))
             "<p class=\"empty-answer\">No answer — the run produced no final message.</p>"
             (str "<div class=\"answer-body\">" (md/->html (:answer run)) "</div>"))
           "<div class=\"ac-foot\">"
           (artifact "answer.md" "answer.md") " "
           (artifact "score.json" "score.json") " "
           (artifact "transcript.jsonl" "transcript") " "
           (artifact "diff.patch" "diff")
           "</div>"
           (diff-html (:diff run))
           "</article>"))))

(defn- answer-grid [site case-def runs models]
  (apply str
         (for [m models
               :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)
                     reps (model/representatives mrs case-def)
                     auto (model/stats (model/by-arm mrs :auto))]
               :when (seq mrs)]
           (str "<div class=\"model-block\"><div class=\"model-block-head\">"
                "<span class=\"m-name\">" (esc (model-name m)) "</span>"
                "<span class=\"m-stat\">auto-load " (:loaded auto) "/" (:n auto)
                " · representative runs, all runs in the ledger</span></div>"
                "<div class=\"answer-grid\">"
                (answer-card site (:control reps))
                (answer-card site (:auto-unloaded reps))
                (answer-card site (:auto-loaded reps))
                (answer-card site (:forced reps))
                "</div></div>"))))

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
        outcome (get-in run [:score :outcome])
        read (cond
               (= :control (:arm run)) ["off" "no skill"]
               (= :forced (:arm run)) ["on" "injected"]
               (:loaded run) ["on" "read"]
               :else ["off" "not read"])
        dir (run-dir run)
        run-link (a site (fs/path dir "answer.md") (str (:run run)))]
    (str "<tr class=\"run-row\" data-model=\"" (attr (:model-slug run))
         "\" data-arm=\"" (name (:arm run)) "\" data-loaded=\""
         (if (:loaded run) "yes" "no") "\">"
         "<td class=\"run-no\">" run-link "</td>"
         "<td><span class=\"arm-badge sm " (name (:arm run)) "\">"
         (esc (model/arm-label (:arm run))) "</span></td>"
         "<td class=\"read-cell " (first read) "\"><span class=\"dot"
         (when (= "on" (first read)) " on") "\"></span>"
         (second read) "</td>"
         "<td><span class=\"outcome\">" (esc (or outcome "?"))
         "</span><span class=\"claim " claim-cls "\">" claim-text "</span></td>"
         "<td>" (apply str (map #(str "<span class=\"chk "
                                      (if (:ok %) "ok" "bad")
                                      "\" title=\""
                                      (attr (str (name (:name %)) ": "
                                                 (if (:ok %) "pass" "fail") " — "
                                                 (:detail %)))
                                      "\">" (esc (:label %)) "</span>")
                                (:checks run)))
         "</td>"
         "<td class=\"answer-excerpt\">"
         (if (str/blank? (str (:answer run)))
           "—"
           (esc (model/plain-excerpt (:answer run)))) "</td>"
         "<td class=\"run-links\">"
         (a site (fs/path dir "answer.md") "answer") " "
         (a site (fs/path dir "diff.patch") "diff") " "
         (a site (fs/path dir "score.json") "score")
         "</td></tr>")))

(defn- ledger [site case-def runs models]
  (let [versions (versions-of case-def runs)
        groups (for [m models
                     :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
                     :when (seq mrs)
                     v versions
                     :let [vrs (filter #(= v (or (:version %) "default")) mrs)]
                     :when (seq vrs)]
                 [m v vrs])]
    (str "<details class=\"ledger\"><summary>All " (count runs)
         " runs · open the ledger</summary>"
         "<p class=\"ledger-help\">Checks: B behavior · G gate · A answer · "
         "S style · F files. Green = pass, red = fail. Filters in the sidebar "
         "apply here.</p>"
         (apply str
                (for [[m v vrs] groups
                      :let [ordered (sort-by (juxt #(case (:arm %)
                                                      :control 0 :auto 1 :forced 2 3)
                                                   :run)
                                             vrs)]]
                  (str "<details class=\"ledger-group\"><summary>"
                       (esc (model-name m)) " · " (esc v) " · " (count vrs)
                       " runs</summary><div class=\"table-scroll\"><table class=\"runs\">"
                       "<thead><tr><th>#</th><th>Arm</th><th>Read</th><th>Result</th>"
                       "<th>Checks</th><th>Answer</th><th>Artifacts</th></tr></thead><tbody>"
                       (apply str (map #(ledger-row site %) ordered))
                       "</tbody></table></div></details>")))
         "</details>")))

(defn- task-section [site case-def runs models]
  (let [crs (filter #(= (:name case-def) (:case %)) runs)
        versions (versions-of case-def crs)]
    (when (seq crs)
      (str "<section class=\"task-section\" id=\"task-" (attr (:name case-def)) "\">"
           "<div class=\"task-head\"><div><div class=\"eyebrow\">Task · "
           (esc (:skill case-def)) "</div><h3>" (esc (:name case-def))
           "</h3></div><div class=\"task-meta\">"
           (if (seq (:versions case-def))
             (esc (str/join ", " versions))
             "single fixture")
           "<br>" (or (:runs case-def) 1) " runs per cell · temp "
           (esc (or (:temperature case-def) "—")) "</div></div>"
           "<p class=\"claim\">" (esc (:claim case-def)) "</p>"
           "<div class=\"skill-links\">"
           (a site (case-file case-def) "case.edn") " · "
           (a site (readme-file case-def) "readme.md")
           "</div>"
           "<div class=\"prompt\"><div class=\"p-label\">Task prompt</div>"
           "<div class=\"p-body\">" (md/->html (:prompt case-def)) "</div></div>"
           (checks-chips case-def)
           (trigger-map site case-def crs models)
           (task-matrix site crs models)
           (or (version-matrix site case-def crs models) "")
           (task-note site case-def crs models)
           (answer-grid site case-def crs models)
           (ledger site case-def crs models)
           "</section>"))))

(defn- sidebar [site opts]
  (let [current (:skill opts)
        skill-page? (= :skill (:page opts))
        base (:base site)
        skill-runs (when current
                     (filter #(= current (get-in % [:case-def :skill]))
                             (:runs site)))
        overview (if skill-page? "../index.html" "index.html")
        method (if skill-page? "../index.html#method" "#method")
        skills (:skills site)
        models (:models site)]
    (str "<aside class=\"sidebar\">"
         (if (:links? site)
           (str "<a class=\"brand\" href=\"" (attr overview) "\">")
           "<span class=\"brand\">")
         "<span class=\"brand-mark\"></span>"
         "<span><b>Clojure skills</b><span>benchmark</span></span>"
         (if (:links? site) "</a>" "</span>")
         "<div class=\"nav\"><div class=\"nav-title\">Report</div>"
         (if (:links? site)
           (str "<a href=\"" (attr overview) "\">Overview</a>")
           "<span>Overview</span>")
         (apply str
                (for [s skills
                      :let [active? (= s current)]]
                  (str (a site (fs/path base "skills" (str s ".html"))
                          (esc s)
                          (str " class=\"" (if active? "active" "") "\""))
                       (when (and skill-page? active?)
                         (apply str
                                (for [c (filter #(= s (:skill %)) (:ordered-cases site))]
                                  (if (:links? site)
                                    (str "<a class=\"sub\" href=\"#task-"
                                         (attr (:name c)) "\">"
                                         (esc (:name c)) "</a>")
                                    (str "<span class=\"sub\">"
                                         (esc (:name c)) "</span>"))))))))
         (when (and (:combined? site)
                    (not skill-page?)
                    (seq models))
           (str "<div class=\"nav-title\">Model reports</div>"
                (apply str
                       (for [m models
                             :let [target (fs/path (:dir m) "index.html")]
                             :when (not= (str (:dir m)) (str base))]
                         (a site target (esc (model-name m)))))))
         (if (:links? site)
           (str "<a href=\"" (attr method) "\">Method &amp; caveats</a>")
           "<span>Method &amp; caveats</span>")
         "</div>"
         (when skill-page?
           (str "<div class=\"filter-head\">Run ledger</div>"
                (when (and (:combined? site)
                           (> (count (distinct (map :model-slug skill-runs))) 1))
                  (str "<div class=\"filter-head\">Model</div>"
                       "<div class=\"filter-group\">"
                       "<button class=\"filter-btn active\" data-group=\"model\" data-value=\"all\">All</button>"
                       (apply str
                              (for [m models
                                    :when (some #(= (:slug m) (:model-slug %))
                                                skill-runs)]
                                (str "<button class=\"filter-btn\" data-group=\"model\" data-value=\""
                                     (attr (:slug m)) "\">"
                                     (esc (model-name m)) "</button>")))
                       "</div>"))
                "<div class=\"filter-group\">"
                "<button class=\"filter-btn active\" data-group=\"arm\" data-value=\"all\">All arms</button>"
                "<button class=\"filter-btn\" data-group=\"arm\" data-value=\"auto\">Auto</button>"
                "<button class=\"filter-btn\" data-group=\"arm\" data-value=\"forced\">Forced</button>"
                "<button class=\"filter-btn\" data-group=\"arm\" data-value=\"control\">Control</button>"
                "</div>"
                "<div class=\"filter-group\">"
                "<button class=\"filter-btn active\" data-group=\"loaded\" data-value=\"all\">Any read state</button>"
                "<button class=\"filter-btn\" data-group=\"loaded\" data-value=\"yes\">Read</button>"
                "<button class=\"filter-btn\" data-group=\"loaded\" data-value=\"no\">Not read</button>"
                "</div>"
                "<div id=\"filter-count\" class=\"filter-count\">"
                (count skill-runs) " runs shown</div>"
                "<button class=\"filter-reset\">Reset filters</button>"))
         "<div class=\"nav-foot\">"
         (esc (str/join " · " (map model-name models))) "<br>"
         (count (:runs site)) " runs · " (esc (agent-label site)) "<br>"
         (when (:combined-dir site)
           (a site (fs/path (:combined-dir site) "index.html") "Combined"))
         "</div></aside>")))

(defn- footer [site]
  (let [models (:models site)
        rel (str (fs/relativize (fs/absolutize (:root site))
                                (fs/absolutize (:base site))))
        source (if (str/starts-with? rel "..") "the results tree" rel)]
    (str "<footer class=\"footer\"><span>Generated from "
         (esc source)
         " · " (count (:runs site)) " runs</span><span>"
         (if (:combined? site)
           (str/join " · "
                     (for [m models
                           :let [target (fs/path (:dir m) "index.html")]
                           :when (not= (str (:dir m)) (str (:base site)))]
                       (a site target (esc (model-name m)))))
           (if (= :skill (:page site))
             (a site (fs/path (:base site) "index.html") "Overview")
             ""))
         (when (and (not (:combined? site)) (:combined-dir site))
           (str " · " (a site (fs/path (:combined-dir site) "index.html") "Combined")))
         "</span></footer>")))

(defn- page [site opts content]
  (str "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n"
       "<meta charset=\"utf-8\">\n"
       "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
       "<title>" (esc (:title opts)) "</title>\n<style>" css "</style>\n</head>\n"
       "<body>\n<div class=\"shell\">\n"
       (sidebar site opts) "\n<main>\n" content "\n</main>\n</div>\n"
       "<script>" script "</script>\n</body>\n</html>\n"))

(defn- overview-header [site]
  (let [combined? (:combined? site)
        model (first (:models site))]
    (str "<header class=\"hero\">"
         "<div class=\"eyebrow\">"
         (if combined?
           "Benchmark report · trigger &amp; effect"
           (str "Model report · " (esc (:label model))))
         "</div>"
         "<h1>" (if combined? "Do the skills load themselves?"
                    "One model, every skill, every task") "</h1>"
         "<p class=\"lede\">"
         (if combined?
           (str "A skill only helps if the agent finds it. Each task runs in three arms: "
                "<strong>control</strong> (no skill), <strong>auto</strong> (the skill is "
                "available and the agent decides), and <strong>forced</strong> (the skill "
                "is injected). The report groups every run by skill, then task, and shows "
                "the answer next to the read event.")
           (str "The same report as the combined page, filtered to one model. It answers "
                "a narrower question: with this model, where did a skill load by itself, "
                "and what changed when it did?"))
         "</p>" (meta-strip site) "</header>")))

(defn- method-section [site]
  (let [runs (:runs site)
        metas (keep model-meta (:models site))
        revisions (distinct (keep :harness-commit metas))
        dirty (for [m (:models site)
                    :when (get-in m [:meta :dirty])]
                (model-name m))
        old-gate? (some (fn [run]
                          (some (fn [[_ rule]] (not (contains? rule :met)))
                                (get-in run [:score :code :use])))
                        runs)
        per-cell (->> (:ordered-cases site) (keep :runs) distinct sort)
        temps (->> (:ordered-cases site) (keep :temperature) distinct sort)
        limits (cond-> []
                 (seq per-cell)
                 (conj (str (str/join " / " per-cell) " runs per cell at temperature "
                            (if (seq temps) (str/join " / " temps) "—")
                            "; read the counts, not a single percentage."))

                 (> (count revisions) 1)
                 (conj (str "Results cross " (count revisions)
                            " harness revisions; they are not averaged silently."))

                 old-gate?
                 (conj (str "Some gate runs predate the met key; the gate is "
                            "recomputed from the recorded used, unused, and illegal status."))

                 (seq dirty)
                 (conj (str "The " (str/join ", " dirty)
                            " tree was dirty at run time; its numbers describe that "
                            "working tree, not a tag."))

                 :always (conj "Small sample: three runs per cell are evidence, not a significance test."))]
    (str "<section class=\"section\" id=\"method\">"
         "<div class=\"section-head\"><div class=\"eyebrow\">Method</div>"
         "<h2>How to read the numbers</h2>"
         "<p class=\"section-desc\">The report is an evidence table, not a leaderboard. "
         "Three runs per cell at temperature 1.0 are a sample, not a significance test.</p></div>"
         "<div class=\"method-grid\">"
         "<div class=\"panel\"><h3>Arms</h3><ul>"
         "<li><b>Control</b> — no skill is visible. It answers “what would the model do anyway?”</li>"
         "<li><b>Auto</b> — the skill is installed; the agent decides whether to open it. "
         "This is the experience a user gets.</li>"
         "<li><b>Forced</b> — the skill body is injected, so loading is guaranteed. "
         "It is the ceiling for “the skill was read”.</li></ul></div>"
         "<div class=\"panel\"><h3>Claim pass</h3>"
         "<p>A run passes when it completes and every check the task defines passes: "
         "behavior, gate, answer, style, files. A timeout is a failed attempt, not a "
         "wrong answer.</p><p style=\"margin-top:.5rem\">The overview bars use attempts "
         "as the denominator. The per-task table also shows the loaded-only denominator, "
         "because that is where the skill actually had a chance to act.</p></div>"
         "<div class=\"panel\"><h3>Limits</h3><ul>"
         (apply str (for [line limits] (str "<li>" (esc line) "</li>")))
         "</ul></div></div>"
         "<div class=\"source-links\"><b>Run metadata</b><ul style=\"margin:.3rem 0 0 1rem;padding:0\">"
         (apply str
                (for [m (:models site)
                      :let [meta (model-meta m)]]
                  (str "<li>" (esc (:label m)) ": "
                       (a site (fs/path (:dir m) "meta.json")
                          (esc (str (:slug m) "/meta.json")))
                       " · harness " (esc (subs (str (or (:harness-commit meta) "?"))
                                                0 (min 10 (count (str (or (:harness-commit meta) "?"))))))
                       (when (:dirty meta) " · dirty tree") "</li>")))
         "</ul>Data: "
         (a site (fs/path (:root site) "bench" "readme.md") "bench/readme.md")
         (apply str
                (for [case-def (:ordered-cases site)]
                  (str " · " (a site (case-file case-def)
                                (str (esc (:name case-def)) "/case.edn")))))
         (apply str
                (for [skill (:skills site)]
                  (str " · " (a site (skill-file site skill)
                                (str (esc skill) "/SKILL.md")))))
         "</div></section>")))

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
          (str (overview-header site)
               "<section class=\"section\" id=\"overview\">"
               (finding site) (kpis site)
               "<div class=\"overview-grid\">" (arm-chart site) (how-to-read) "</div>"
               "<div class=\"section-head\" style=\"margin-top:2.4rem\">"
               "<div class=\"eyebrow\">Skills</div><h2>Skills at a glance</h2></div>"
               (skill-cards site)
               (when combined? (model-comparison site))
               "</section>"
               (method-section site)
               (footer site)))))

(defn render-skill
  "One skill page: all its tasks, all page models, answer cards, ledger."
  [site skill]
  (let [site (assoc site :page :skill :page-dir (fs/path (:base site) "skills"))
        runs (filter #(= skill (get-in % [:case-def :skill])) (:runs site))
        cases (filter #(= skill (:skill %)) (:ordered-cases site))
        models (:models site)]
    (page site {:page :skill
                :skill skill
                :title (if (:combined? site)
                         (str skill " — Clojure skills benchmark")
                         (str skill " — " (model-name (first (:models site)))
                              " — Clojure skills benchmark"))}
          (str (skill-header site skill runs)
               (per-model-table site skill runs)
               (skill-reading site skill runs)
               (apply str (map #(task-section site % runs models) cases))
               (footer site)))))
