import type { ReactNode } from 'react'

/**
 * Tiny, safe Markdown renderer for assistant answers: paragraphs, bullet lists, **bold**, `code`, and citation
 * headers like [Source: file.pdf, Version: 1, Page: 3] shown as small badges. Text is rendered as React nodes
 * (never as HTML), so nothing coming from the model or from documents can inject markup.
 */
function inline(text: string, keyPrefix: string): ReactNode[] {
  const parts = text.split(/(\*\*[^*]+\*\*|`[^`]+`|\[Source:[^\]]+\])/g)
  return parts.filter((p) => p !== '').map((p, i) => {
    const key = `${keyPrefix}-${i}`
    if (p.startsWith('**') && p.endsWith('**')) return <strong key={key}>{p.slice(2, -2)}</strong>
    if (p.startsWith('`') && p.endsWith('`')) return <code key={key}>{p.slice(1, -1)}</code>
    if (p.startsWith('[Source:')) return <span className="cite" key={key}>{p.slice(1, -1).replace('Source: ', '')}</span>
    return <span key={key}>{p}</span>
  })
}

export function Markdown({ text }: { text: string }) {
  const blocks: ReactNode[] = []
  let list: string[] = []
  const flush = () => {
    if (list.length) {
      const items = list
      blocks.push(<ul key={`ul-${blocks.length}`}>{items.map((l, i) => <li key={i}>{inline(l, `li-${blocks.length}-${i}`)}</li>)}</ul>)
      list = []
    }
  }
  for (const raw of text.split('\n')) {
    const line = raw.trim()
    const bullet = /^([*-]|\d+\.)\s+(.*)$/.exec(line)
    if (bullet) { list.push(bullet[2]); continue }
    flush()
    if (line === '') continue
    const heading = /^#{1,4}\s+(.*)$/.exec(line)
    blocks.push(<p key={`p-${blocks.length}`}>{inline(heading ? `**${heading[1].replace(/\*+/g, '')}**` : line, `p-${blocks.length}`)}</p>)
  }
  flush()
  return <div className="md">{blocks}</div>
}