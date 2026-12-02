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
.finding p {
  font-family: var(--font-serif);
  font-size: 1.32rem;
  line-height: 1.35;
  letter-spacing: -0.01em;
  color: var(--ink);
  max-width: 74ch;
}
.finding b { font-weight: 500; color: var(--accent); }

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
.arm-value { font-family: var(--font-mono); font-size: 0.66rem; color: var(--ink); text-align: right; white-space: nowrap; }
.arm-value span { display: block; color: var(--soft); font-size: 0.6rem; }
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
.disc-sub { font-size: 0.72rem; color: var(--soft); margin-top: 0.4rem; display: block; }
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
  font-size: 0.74rem;
  color: var(--muted);
}
.disc-rows b { font-family: var(--font-mono); font-weight: 500; color: var(--ink); font-size: 0.7rem; white-space: nowrap; }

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
  font-size: 0.58rem;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--soft);
  margin-bottom: 0.25rem;
  white-space: nowrap;
}
.teaser-arms b {
  display: block;
  font-family: var(--font-mono);
  font-size: 0.7rem;
  font-weight: 500;
  color: var(--ink);
  white-space: nowrap;
}
.teaser-verdict { margin: 0.45rem 0 0.1rem; }
.verdict-panel {
  background: var(--card);
  border: 1px solid var(--rule);
  border-radius: 6px;
  padding: 1rem 1.1rem;
  margin-top: 1.2rem;
}
.vp-head { display: flex; align-items: baseline; gap: 0.8rem; margin-bottom: 0.65rem; flex-wrap: wrap; }
.vp-label { font-family: var(--font-mono); font-size: 0.58rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); }
.vp-detail { font-size: 0.8rem; color: var(--muted); }
.vp-counts { display: flex; flex-wrap: wrap; gap: 0.5rem 1.2rem; font-family: var(--font-mono); font-size: 0.62rem; color: var(--soft); }
.vp-counts b { color: var(--ink); font-weight: 500; }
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
.privacy-note { margin-top: 0.9rem; font-size: 0.7rem; color: var(--soft); font-family: var(--font-mono); }

.skill-section { border-top: 1px solid var(--rule-strong); margin-top: 3.5rem; padding-top: 2.2rem; }
.skill-head { display: grid; grid-template-columns: 1fr auto; gap: 1.2rem; align-items: start; }
.skill-head h2 { margin-bottom: 0.5rem; }
.skill-head .desc { color: var(--muted); font-size: 0.86rem; max-width: 68ch; }
.skill-links { display: flex; flex-wrap: wrap; gap: 0.45rem; margin-top: 0.8rem; font-family: var(--font-mono); font-size: 0.62rem; }
.skill-links a { border-bottom: 1px solid rgba(46,90,168,0.3); }
.tags { display: flex; flex-wrap: wrap; gap: 0.35rem; justify-content: flex-end; padding-top: 0.2rem; }
.tag {
  font-family: var(--font-mono);
  font-size: 0.6rem;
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
.cell-sub { display: block; font-family: var(--font-mono); font-size: 0.58rem; color: var(--soft); white-space: nowrap; margin-top: 0.12rem; }
.cell-num.ok { color: var(--ok); }
.cell-num.bad { color: var(--bad); }
.cell-num.muted { color: var(--soft); }
.bad-cell { color: var(--bad); font-weight: 600; }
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
.tm-title { font-family: var(--font-mono); font-size: 0.6rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); margin-bottom: 0.55rem; }
.tm-row { display: grid; grid-template-columns: 11.5rem repeat(var(--versions), 1fr); gap: 0.5rem; align-items: center; padding: 0.28rem 0; border-top: 1px solid var(--rule); }
.tm-row.head { border-top: 0; padding-top: 0; }
.tm-row .m { font-size: 0.72rem; color: var(--muted); }
.tm-row.head .m { font-family: var(--font-mono); font-size: 0.6rem; letter-spacing: 0.1em; text-transform: uppercase; color: var(--soft); }
.tm-cell { font-family: var(--font-mono); font-size: 0.62rem; color: var(--soft); }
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
.prompt .p-label { font-family: var(--font-mono); font-size: 0.6rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--soft); margin-bottom: 0.45rem; }
.prompt .p-body { font-size: 0.82rem; color: var(--ink); }
.prompt .p-body p { margin: 0; }
.checks { display: flex; flex-wrap: wrap; gap: 0.4rem; margin-top: 0.8rem; }
.check-chip {
  font-family: var(--font-mono);
  font-size: 0.6rem;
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
  font-size: 0.64rem;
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
  font-size: 0.62rem;
  color: var(--muted);
}
.ledger-group > summary:hover { color: var(--ink); }
.table-scroll { overflow-x: auto; }
.runs { width: 100%; border-collapse: collapse; font-size: 0.72rem; }
.runs th {
  text-align: left;
  font-family: var(--font-mono);
  font-size: 0.58rem;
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
.claim { font-family: var(--font-mono); font-size: 0.58rem; letter-spacing: 0.04em; text-transform: uppercase; }
.claim.ok { color: var(--ok); }
.claim.bad { color: var(--bad); }
.claim.warn { color: var(--warn); }
.chk {
  display: inline-block;
  min-width: 1.25rem;
  text-align: center;
  font-family: var(--font-mono);
  font-size: 0.58rem;
  border-radius: 2px;
  padding: 0.06rem 0.22rem;
  margin-right: 0.12rem;
}
.chk.ok { color: var(--ok); background: var(--ok-tint); }
.chk.bad { color: var(--bad); background: var(--bad-tint); }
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
  .overview-grid, .method-grid { grid-template-columns: 1fr; }
  .skill-teasers { grid-template-columns: 1fr; }
  .skill-head { grid-template-columns: 1fr; }
  .tags { justify-content: flex-start; }
  main { max-width: none; }
}
@media (max-width: 620px) {
  .arm-row { grid-template-columns: 6.5rem 1fr 4.6rem; }
  .tm-row { grid-template-columns: 7.5rem repeat(var(--versions), 1fr); }
  .task-head { display: block; }
  .task-meta { text-align: left; margin-top: 0.4rem; }
  .runs .answer-excerpt { display: none; }
}
@media print {
  .sidebar, .ledger > summary, .run-links { display: none; }
  .shell { display: block; padding: 0; max-width: none; }
  .table-scroll { overflow: visible; }
  .section, .skill-section, .task-section { break-inside: auto; }
  .panel, .note, .prompt, .trigger-map, .matrix { break-inside: avoid; }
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

(defn- verdict-panel [runs]
  (let [v (model/verdict runs)
        {:keys [auto loaded loaded-claims control control-claims forced forced-claims delta]}
        (model/effect runs)]
    [:div.verdict-panel
     [:div.vp-head
      [:span.vp-label "Verdict"]
      [:span.vp-detail (:detail v)
       (when (:provisional? v)
         " Fewer than three runs per compared arm: one run can flip this.")]]
     [:div.vp-counts
      [:span {:title "With-skill runs where the agent opened SKILL.md"}
       [:b "skill loaded"] " " (model/frac loaded auto)]
      [:span {:title "Loaded runs that passed every check"}
       [:b "passed when loaded"] " " (model/frac loaded-claims loaded)]
      [:span {:title "No-skill runs that passed every check"}
       [:b "no skill passed"] " " (model/frac control-claims control)]
      [:span {:title "Prompt-injected runs that passed every check"}
       [:b "with prompt passed"] " " (model/frac forced-claims forced)]
      (when delta
        [:span {:title "Loaded pass rate minus no-skill pass rate, in points"}
         [:b "effect"] " " (signed delta) " pts"])]]))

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
   [:span [:b "Models"] " " (map model-chip (:models site))]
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
      (list [:span {:class (classes "cell-num" cls)} (model/frac claims n)]
            [:span.cell-sub sub]))))

(defn- loaded-cell [stats]
  (if (zero? (:loaded stats))
    [:span.cell-num.muted "—"]
    (stat-cell (:loaded-claims stats) (:loaded stats)
               :timeouts (:timeouts stats))))

(defn- check-table
  "Which check fails, by arm, over completed runs. A check a case does not
  define is absent from the table rather than a pass."
  [label runs]
  (let [stats (model/check-stats runs)]
    (when (seq stats)
      (list
       [:div.subhead (str "Check pass rate · " label)]
       [:div.table-scroll
        [:table.matrix.compact.check-matrix
         [:thead
          [:tr [:th "Check"] [:th "No skill"] [:th "With skill"]
           [:th "With skill, loaded"] [:th "With prompt"]]]
         [:tbody
          (for [k model/check-order
                :let [row (get stats k)]
                :when row]
            [:tr
             [:td.model (model/check-label k)]
             (for [arm [:control :auto :loaded :forced]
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
   [:div.arm-value (model/frac claims n)
    " " [:span (model/fmt-pct claims n)]]])

(defn- arm-chart
  "Pass rate of the three arms and nothing else: the loaded-only split is a
  discovery metric and lives in its own panel."
  [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        forced (model/stats (model/by-arm (:runs site) :forced))]
    [:div.panel
     [:h3 "Pass rate by arm"]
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
        [:span.disc-sub (model/frac (:loaded auto) (:n auto))
         " with-skill runs opened SKILL.md"]
        (when (pos? (:loaded auto))
          [:div.disc-rows
           [:div [:span "passed when read"]
            [:b (model/frac (:loaded-claims auto) (:loaded auto)) " · "
             (model/fmt-pct (:loaded-claims auto) (:loaded auto))]]
           (when (pos? (:unloaded auto))
             [:div [:span "passed when not read"]
              [:b (model/frac (:unloaded-claims auto) (:unloaded auto)) " · "
               (model/fmt-pct (:unloaded-claims auto) (:unloaded auto))]])])))]))

(defn- finding [site]
  (let [auto (model/stats (model/by-arm (:runs site) :auto))
        control (model/stats (model/by-arm (:runs site) :control))
        paired (model/paired (:runs site))]
    [:div.finding
     [:div.f-label "Finding"]
     [:p "With the skill the agent passed "
      [:b (model/frac (:claims auto) (:n auto))] " ("
      (model/fmt-pct (:claims auto) (:n auto))
      ") of its runs; without it "
      [:b (model/frac (:claims control) (:n control))] " ("
      (model/fmt-pct (:claims control) (:n control)) "). "
      (if (pos? (:cells paired))
        (str "Loaded runs beat no skill in " (:wins paired) " of "
             (:cells paired) " matched cells (" (:ties paired)
             (if (= 1 (:ties paired)) " tie" " ties") ", "
             (:losses paired)
             (if (= 1 (:losses paired)) " loss" " losses") ").")
        "No matched cell has both a loaded and a no-skill run.")]]))

(defn- teaser-rate
  "A count and percentage for one card stat, or an em dash with no runs."
  [claims n]
  (if (zero? n)
    "—"
    (str (model/frac claims n) " · " (model/fmt-pct claims n))))

(defn- skill-cards
  "One card per skill, split the way the overview panels are: the verdict, the
  discovery rate with its bar, and the three arms. The `loads x/y` tag is
  absent because the discovery row already states it, and the per-model split
  lives in the model comparison table and on the skill page."
  [site]
  [:div.skill-teasers
   (for [skill (:skills site)
         :let [runs (filter #(= skill (get-in % [:case-def :skill]))
                            (:runs site))
               auto (model/stats (model/by-arm runs :auto))
               control (model/stats (model/by-arm runs :control))
               forced (model/stats (model/by-arm runs :forced))
               v (model/verdict runs)
               tags (cond-> [(model/verdict-tag v)]
                      (:provisional? v)
                      (conj {:kind "warn" :label "provisional"}))
               body (list
                     [:div.teaser-top [:h3 skill]
                      [:span.runs (plural (count runs) "run")]]
                     [:div.teaser-verdict
                      (for [{:keys [kind label]} tags]
                        [:span {:class (classes "tag" kind)} label])]
                     [:p (get-in site [:descriptions skill] "")]
                     [:div.teaser-stat
                      [:span "Skill loaded"]
                      [:b (teaser-rate (:loaded auto) (:n auto))]]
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
  (list
   [:div.section-head {:style "margin-top:2.4rem"}
    [:div.eyebrow "Models"] [:h2 "Model comparison"]]
   [:table.matrix
    [:thead
     [:tr [:th "Model"] [:th "Skill loaded"] [:th "With skill passed"]
      [:th "Passed when loaded"] [:th "No skill passed"] [:th "With prompt passed"]]]
    [:tbody
     (for [m (:models site)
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
        [:td (stat-cell (:loaded auto) (:n auto))]
        [:td (stat-cell (:claims auto) (:n auto))]
        [:td (loaded-cell auto)]
        [:td (stat-cell (:claims control) (:n control)
                        :timeouts (:timeouts control))]
        [:td (stat-cell (:claims forced) (:n forced)
                        :timeouts (:timeouts forced))]])]]))

(defn- skill-header [site skill runs]
  (let [tags (model/skill-tags runs)
        title (if (public? site)
                (repo-a site (str ".apm/skills/" skill "/SKILL.md") skill)
                (a site (skill-file site skill) skill
                   {:title "The skill under test"}))]
    [:header.hero
     [:div.eyebrow "Skill · " (plural (count runs) "run")
      (when-not (:combined? site)
        (str " · " (model-name (first (:models site)))))]
     [:div.skill-head
      [:div
       [:h1 title]
       [:p.lede (get-in site [:descriptions skill] "")]
       (when (public? site)
         [:div.install-line
          [:code (str "apm install " (or (:repo-slug site) "just-sultanov/clojure-skills")
                      (when-let [v (:package-version site)] (str "#v" v))
                      " --skill " skill " --target agent-skills")]])]
      (when (seq tags)
        [:div.tags
         (for [{:keys [kind label]} tags]
           [:span {:class (classes "tag" kind)} label])])]]))

(defn- per-model-table [site _skill runs]
  (let [models (filter (fn [m] (some #(= (:slug m) (:model-slug %)) runs))
                       (:models site))]
    [:div.table-scroll
     [:table.matrix
      [:thead
       [:tr [:th "Model"] [:th "Skill loaded"] [:th "With skill passed"]
        [:th "Passed when loaded"] [:th "No skill passed"] [:th "With prompt passed"]]]
      [:tbody
       (for [m models
             :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)
                   auto (model/stats (model/by-arm mrs :auto))
                   control (model/stats (model/by-arm mrs :control))
                   forced (model/stats (model/by-arm mrs :forced))]]
         [:tr
          [:td.model (model-name m)]
          [:td (stat-cell (:loaded auto) (:n auto))]
          [:td (stat-cell (:claims auto) (:n auto))]
          [:td (loaded-cell auto)]
          [:td (stat-cell (:claims control) (:n control)
                          :timeouts (:timeouts control))]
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

(defn- trigger-map [_site case-def runs models]
  (let [versions (versions-of case-def runs)]
    [:div.trigger-map {:style (str "--versions:" (count versions))}
     [:div.tm-title "Did the skill load by itself?"]
     [:div.tm-row.head
      [:div.m "Model"]
      (for [v versions]
        [:div.m v])]
     (for [m models
           :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
           :when (seq mrs)]
       [:div.tm-row
        [:div.m (model-name m)]
        (for [v versions
              :let [vr (sort-by :run
                                (filter #(and (= :auto (:arm %))
                                              (= v (or (:version %) "default")))
                                        mrs))]]
          (if (empty? vr)
            [:div.tm-cell "—"]
            [:div.tm-cell
             (for [r vr
                   :let [title (str (model-name m) " · " v
                                    " · run " (:run r) " · "
                                    (if (:loaded r) "read" "not read"))]]
               [:span {:class (classes "dot" (when (:loaded r) "on"))
                       :title title}])
             " "
             [:span (count (filter :loaded vr)) "/" (count vr)]]))])
     [:div.tm-legend
      [:span [:span.dot.on] " read SKILL.md"]
      [:span [:span.dot] " not read"]]]))

(defn- task-matrix [_site runs models]
  [:div.table-scroll
   [:table.matrix
    [:thead
     [:tr [:th "Model"] [:th "Skill loaded"] [:th "With skill passed"]
      [:th "Passed when loaded"] [:th "No skill passed"] [:th "With prompt passed"]]]
    [:tbody
     (for [m models
           :let [mrs (filter #(= (:slug m) (:model-slug %)) runs)]
           :when (seq mrs)
           :let [auto (model/stats (model/by-arm mrs :auto))
                 control (model/stats (model/by-arm mrs :control))
                 forced (model/stats (model/by-arm mrs :forced))]]
       [:tr
        [:td.model (model-name m)]
        [:td (stat-cell (:loaded auto) (:n auto))]
        [:td (stat-cell (:claims auto) (:n auto))]
        [:td (loaded-cell auto)]
        [:td (stat-cell (:claims control) (:n control)
                        :timeouts (:timeouts control))]
        [:td (stat-cell (:claims forced) (:n forced)
                        :timeouts (:timeouts forced))]])]]])

(defn- version-matrix [_site case-def runs models]
  (let [versions (versions-of case-def runs)]
    (when (> (count versions) 1)
      (list
       [:div.subhead "By version"]
       [:div.table-scroll
        [:table.matrix.compact
         [:thead
          [:tr [:th "Model"] [:th "Version"] [:th "No skill passed"]
           [:th "Passed when loaded"] [:th "With prompt passed"]]]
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
             [:td (loaded-cell auto)]
             [:td (stat-cell (:claims forced) (:n forced)
                             :timeouts (:timeouts forced))]])]]]))))

(defn- gate-arm-cell
  "One arm's gate counts as a single self-describing cell: `N used`, `N
  illegal` (highlighted), or an em dash when the arm never touched the form.
  A row where no arm touched it carries no gate evidence and is dropped."
  [arm]
  (let [parts (->> [(when (pos? (:used arm))
                      (str (:used arm) " used"))
                    (when (pos? (:illegal arm))
                      [:span {:class (classes "mono-cell" "bad-cell")}
                       (str (:illegal arm) " illegal")])]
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

(defn- task-note [case-def]
  [:div.note
   [:div.reading
    [:b "What to look for."] " "
    (h2/raw (md/inline->html (reading-of case-def)))]])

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
    [:details.ledger
     [:summary "All " (plural (count runs) "run") " · open the ledger"]
     (when help?
       [:p.ledger-help "Checks: B behavior · G gate · A answer · "
        "S style · F files. Green = pass, red = fail. Diff opens the model's "
        "fixture edits. Filters in the sidebar apply here."])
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

(defn- task-section [site case-def runs models first?]
  (let [crs (filter #(= (:name case-def) (:case %)) runs)
        versions (versions-of case-def crs)
        case-path (str "bench/scenarios/" (:skill case-def) "/"
                       (:name case-def) "/case.edn")
        readme-path (str "bench/scenarios/" (:skill case-def) "/"
                         (:name case-def) "/readme.md")]
    (when (seq crs)
      [:section.task-section {:id (str "task-" (:name case-def))}
       [:div.task-head
        [:div
         [:div.eyebrow "Task"]
         [:h3 (:name case-def)]]
        [:div.task-meta
         (if (seq (:versions case-def))
           (str/join ", " versions)
           "single fixture")]]
       [:p.claim (:claim case-def)]
       [:div.skill-links
        (if (public? site)
          (list (repo-a site case-path "case.edn") " · "
                (repo-a site readme-path "readme.md"))
          (list (a site (case-file case-def) "case.edn") " · "
                (a site (readme-file case-def) "readme.md")))]
       [:div.prompt
        [:div.p-label "Task prompt"]
        [:div.p-body (h2/raw (md/->html (:prompt case-def)))]]
       (checks-chips case-def)
       (trigger-map site case-def crs models)
       (task-matrix site crs models)
       (version-matrix site case-def crs models)
       (gate-table case-def crs)
       (check-table "this task" crs)
       (task-note case-def)
       (ledger site case-def crs models first?)])))

(defn- brand [site overview]
  (let [content (list [:span.brand-mark]
                      [:span [:b "Clojure skills"] [:span "benchmark"]])]
    (if (:links? site)
      [:a.brand {:href overview} content]
      [:span.brand content])))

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
    [:aside.sidebar
     [:div.brand-wrap
      (brand site overview)
      (when-let [m (brand-meta site)]
        [:div.brand-meta m])]
     [:div.nav
      [:div.nav-title "Report"]
      (if (:links? site)
        [:a {:href overview} "Overview"]
        [:span "Overview"])
      (for [s skills
            :let [active? (= s current)]]
        (list
         (a site (fs/path base "skills" (str s ".html")) s
            {:class (when active? "active")})
         (when (and skill-page? active?)
           (for [c (filter #(= s (:skill %)) (:ordered-cases site))]
             (if (:links? site)
               [:a.sub {:href (str "#task-" (:name c))} (:name c)]
               [:span.sub (:name c)])))))
      (when (and (:combined? site)
                 (not (public? site))
                 (not skill-page?)
                 (seq models))
        (list
         [:div.nav-title "Model reports"]
         (for [m models
               :let [target (fs/path (:dir m) "index.html")]
               :when (not= (str (:dir m)) (str base))]
           (a site target (model-name m)))))
      (if (:links? site)
        [:a {:href method} "Method & caveats"]
        [:span "Method & caveats"])]
     (when skill-page?
       (list
        [:div.filter-head "Run ledger filters"]
        (when (and (:combined? site)
                   (> (count (distinct (map :model-slug skill-runs))) 1))
          (list
           [:div.filter-label "Model"]
           [:div.filter-group
            [:button.filter-btn.active {:data-group "model" :data-value "all"} "All"]
            (for [m models
                  :when (some #(= (:slug m) (:model-slug %))
                              skill-runs)]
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
         {:data-total (count skill-runs)}
         "Showing all " (plural (count skill-runs) "run")]
        [:button.filter-reset "Reset filters"]))
     (when (:combined-dir site)
       [:div.nav-foot
        (a site (fs/path (:combined-dir site) "index.html") "Combined")])]))

(defn- footer [site]
  (let [models (:models site)
        rel (str (fs/relativize (fs/absolutize (:root site))
                                (fs/absolutize (:base site))))
        source (if (str/starts-with? rel "..") "the results tree" rel)]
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
          (if (= :skill (:page site))
            (a site (fs/path (:base site) "index.html") "Overview")
            ""))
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
           [:main content]]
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
            "Do the skills load themselves?"
            "One model, every skill, every task")]
     [:p.lede
      (if (public? site)
        (list "A public report for choosing a skill: does the agent find it without "
              "being told, and does the result change when it does?")
        (if combined?
          (list "A skill only helps if the agent finds it. Each task runs in three arms: "
                [:strong "No skill"] " (no skill visible), "
                [:strong "With skill"] " (the skill is available and the agent decides), and "
                [:strong "With prompt"] " (the skill is injected). The report groups every "
                "run by skill, then task, and shows the answer next to the read event.")
          (str "The same report as the combined page, filtered to one model. It answers "
               "a narrower question: with this model, where did a skill load by itself, "
               "and what changed when it did?")))]
     (meta-strip site)]))

(defn- method-section [site]
  (let [metas (keep model-meta (:models site))
        revisions (distinct (keep :harness-commit metas))
        dirty (for [m (:models site)
                    :when (get-in m [:meta :dirty])]
                (model-name m))
        per-cell (->> (:ordered-cases site) (keep :runs) distinct sort)
        temps (->> (:ordered-cases site) (keep :temperature) distinct sort)
        sample (if (seq per-cell)
                 (str (str/join " / " per-cell) " runs per cell at temperature "
                      (if (seq temps) (str/join " / " temps) "—")
                      ": evidence, not a significance test — read the counts, "
                      "not a single percentage.")
                 "Small samples are evidence, not a significance test.")
        limits (cond-> [sample]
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
       [:h3 "Task pages"]
       [:ul.how-list
        [:li [:b "Read the dots."] " One dot is one run. A filled dot means the agent opened "
         [:code "SKILL.md"] "; an empty one means it did not."]
        [:li [:b "Open the ledger."]
         (if (public? site)
           " Every run is listed with its arm, read state, failed checks, and the diff it produced."
           " Every run is listed with its arm, read state, failed checks, the diff it produced, an answer excerpt, and links to the raw artifacts.")]]]
      [:div.panel
       [:h3 "Claim pass"]
       [:p "A run passes when it completes and every check the task defines passes: "
        "behavior, gate, answer, style, files. A timeout is a failed attempt, not a "
        "wrong answer."]
       [:p {:style "margin-top:.5rem"} "The overview bars use attempts "
        "as the denominator. The per-task table also shows the loaded-only denominator, "
        "because that is where the skill actually had a chance to act."]]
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
  "One skill page: all its tasks, all page models, the run ledger."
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
          (skill-header site skill runs)
          (verdict-panel runs)
          (per-model-table site skill runs)
          (map-indexed (fn [i case-def]
                         (task-section site case-def runs models (zero? i)))
                       cases)
          (footer site))))
