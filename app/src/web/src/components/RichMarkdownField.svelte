<script lang="ts">
  import { onMount } from "svelte";
  import { createEventDispatcher } from "svelte";

  export let initialMarkdown: string = "";
  export let placeholder: string = "";

  const dispatch = createEventDispatcher();

  const MD_SENT = "";
  const ZWSP = "​";
  const PLAIN_TAIL_AFTER_LINE_BOLD = `\n\n${ZWSP}`;

  let rootEl: HTMLDivElement;

  function stripMdSent(s: string): string {
    return s.split(MD_SENT).join("");
  }

  function normalizeMarkdownForSave(md: string): string {
    return md.replace(/^\s+/, "").replace(/(?:\r?\n)+$/g, "").split(ZWSP).join("");
  }

  function serializeInlineDom(node: Node): string {
    let s = "";
    for (let c = node.firstChild; c; c = c.nextSibling) {
      if (c.nodeType === Node.TEXT_NODE) s += (c as Text).data;
      else if (c.nodeName === "STRONG" || c.nodeName === "B") s += `**${serializeInlineDom(c)}**`;
      else s += serializeInlineDom(c);
    }
    return s;
  }

  function serializeParagraphLikeBlock(el: HTMLElement): string {
    if (!el.firstChild) return "";
    if (el.childNodes.length === 1 && el.firstChild.nodeName === "BR") return "";
    return serializeInlineDom(el);
  }

  function serializeRootToMarkdown(root: HTMLElement): string {
    const blocks = Array.from(root.children) as HTMLElement[];
    if (blocks.length === 0) {
      let s = "";
      for (let c = root.firstChild; c; c = c.nextSibling) {
        if (c.nodeType === Node.TEXT_NODE) s += (c as Text).data;
        else if (c.nodeType === Node.ELEMENT_NODE) s += serializeInlineDom(c as HTMLElement);
      }
      return s;
    }
    const parts: string[] = [];
    for (const el of blocks) {
      if (el.tagName === "P" || el.tagName === "DIV") {
        parts.push(serializeParagraphLikeBlock(el));
      } else if (el.tagName === "UL") {
        const lines: string[] = [];
        for (const li of Array.from(el.querySelectorAll(":scope > li"))) {
          lines.push(`- ${serializeInlineDom(li)}`);
        }
        parts.push(lines.join("\n"));
      } else if (el.tagName === "OL") {
        const lines: string[] = [];
        Array.from(el.querySelectorAll(":scope > li")).forEach((li, idx) => {
          lines.push(`${idx + 1}. ${serializeInlineDom(li)}`);
        });
        parts.push(lines.join("\n"));
      } else {
        parts.push(serializeInlineDom(el));
      }
    }
    return parts.join("\n\n");
  }

  function parseInlineToFragment(text: string, doc: Document): DocumentFragment {
    const frag = doc.createDocumentFragment();
    if (!text) return frag;
    const re = /\*\*([\s\S]*?)\*\*/g;
    let last = 0;
    let m: RegExpExecArray | null;
    while ((m = re.exec(text)) !== null) {
      if (m.index > last) frag.appendChild(doc.createTextNode(text.slice(last, m.index)));
      const strong = doc.createElement("strong");
      strong.appendChild(doc.createTextNode(m[1]));
      frag.appendChild(strong);
      last = m.index + m[0].length;
    }
    if (last < text.length) frag.appendChild(doc.createTextNode(text.slice(last)));
    return frag;
  }

  function markdownToBlocks(md: string, doc: Document): HTMLElement[] {
    const lines = md.replace(/\r\n/g, "\n").replace(/\r/g, "\n").split("\n");
    const blocks: HTMLElement[] = [];
    let i = 0;
    while (i < lines.length) {
      const line = lines[i];
      const ul = line.match(/^\s*[-*]\s+(.*)$/);
      const ol = line.match(/^\s*\d+\.\s+(.*)$/);
      if (ul) {
        const ulEl = doc.createElement("ul");
        while (i < lines.length) {
          const m = lines[i].match(/^\s*[-*]\s+(.*)$/);
          if (!m) break;
          const li = doc.createElement("li");
          li.appendChild(parseInlineToFragment(m[1], doc));
          if (!li.firstChild) li.appendChild(doc.createElement("br"));
          ulEl.appendChild(li);
          i++;
        }
        blocks.push(ulEl);
        continue;
      }
      if (ol) {
        const olEl = doc.createElement("ol");
        while (i < lines.length) {
          const m = lines[i].match(/^\s*\d+\.\s+(.*)$/);
          if (!m) break;
          const li = doc.createElement("li");
          li.appendChild(parseInlineToFragment(m[1], doc));
          if (!li.firstChild) li.appendChild(doc.createElement("br"));
          olEl.appendChild(li);
          i++;
        }
        blocks.push(olEl);
        continue;
      }
      if (line === "") { i++; continue; }
      const paraLines: string[] = [];
      while (i < lines.length) {
        const L = lines[i];
        if (L === "") break;
        if (/^\s*[-*]\s+/.test(L) || /^\s*\d+\.\s+/.test(L)) break;
        paraLines.push(L);
        i++;
      }
      const p = doc.createElement("p");
      const body = paraLines.join("\n");
      if (body) p.appendChild(parseInlineToFragment(body, doc));
      else p.appendChild(doc.createElement("br"));
      blocks.push(p);
    }
    if (blocks.length === 0) {
      const p = doc.createElement("p");
      p.appendChild(doc.createElement("br"));
      blocks.push(p);
    }
    return blocks;
  }

  function clearEditor(root: HTMLDivElement) {
    while (root.firstChild) root.removeChild(root.firstChild);
  }

  function setMarkdownIntoRoot(root: HTMLDivElement, md: string) {
    clearEditor(root);
    for (const b of markdownToBlocks(md, root.ownerDocument!)) root.appendChild(b);
  }

  function getMarkdown(): string {
    if (!rootEl) return "";
    let md = stripMdSent(serializeRootToMarkdown(rootEl));
    if (!md.trim()) {
      const raw = (rootEl.innerText ?? rootEl.textContent ?? "").replace(/ /g, " ");
      const fallback = normalizeMarkdownForSave(stripMdSent(raw));
      if (fallback.trim()) return fallback;
    }
    return md;
  }

  export function getEditorMarkdown(): string {
    return getMarkdown();
  }

  export function setEditorMarkdown(md: string) {
    if (!rootEl) return;
    setMarkdownIntoRoot(rootEl, stripMdSent(md));
  }

  function onInput() {
    dispatch("change", { markdown: getMarkdown() });
  }

  onMount(() => {
    if (initialMarkdown) {
      setMarkdownIntoRoot(rootEl, stripMdSent(initialMarkdown));
    }
  });
</script>

<div
  bind:this={rootEl}
  class="rich-markdown-field"
  contenteditable="true"
  role="textbox"
  aria-multiline="true"
  spellcheck="true"
  data-placeholder={placeholder}
  on:input={onInput}
/>

<style>
  .rich-markdown-field {
    outline: none;
    padding: 16px;
    min-height: 120px;
    max-height: 60vh;
    overflow-y: auto;
    font-size: 15px;
    line-height: 1.6;
    color: var(--md-notepad-ink);
    background: var(--md-paper);
    border-radius: 12px;
    border: 1px solid var(--md-divider);
  }
  .rich-markdown-field:focus {
    border-color: var(--md-accent);
  }
  .rich-markdown-field:empty::before {
    content: attr(data-placeholder);
    color: var(--md-notepad-hint);
  }
  .rich-markdown-field :global(ul), .rich-markdown-field :global(ol) {
    padding-left: 24px;
  }
  .rich-markdown-field :global(li) {
    margin-bottom: 4px;
  }
  .rich-markdown-field :global(p) {
    margin-bottom: 8px;
  }
  .rich-markdown-field :global(strong) {
    font-weight: 600;
  }
</style>
