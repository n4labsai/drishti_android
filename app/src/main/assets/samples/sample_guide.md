# Drishti Mobile Reading Guide

Drishti is a fast, low-RAM, read-only universal file viewer powered by the Blood programming language. On Android, Markdown, Word, OpenDocument, RTF, EPUB, PDF, and plain text files automatically wrap cleanly to match your phone's screen width without requiring horizontal scrolling.

## Supported Highlights

- **Documents:** Markdown (`.md`), Word (`.docx`), OpenDocument (`.odt`), RTF (`.rtf`), EPUB (`.epub`), and PDF (`.pdf`)
- **Spreadsheets & Data:** Excel (`.xlsx`), OpenDocument Sheet (`.ods`), CSV/TSV, JSON, YAML, TOML, and XML
- **Web & Code:** HTML with live **Page / Source / Split** switching, plus syntax highlighting for Blood, Python, Rust, Go, JavaScript, TypeScript, C, Shell, SQL, and CSS
- **Media & Archives:** PNG, JPEG, GIF, WebP with pinch-to-zoom, plus interactive ZIP browsing

```blood
pub fn greet(name: str) -> str {
    "See any file, instantly — hello $name!"
}
```

| Format | Mobile Behavior |
| --- | --- |
| Markdown / DOCX / TXT | Auto-wraps to viewport |
| XLSX / CSV / Code | Horizontal scroll + optional wrap |
| HTML | Page, Source, or Split view |
