// Mermaid 初始化（依赖 ./_shared/js/mermaid.min.js 先加载）
mermaid.initialize({
  startOnLoad: true,
  theme: 'neutral',
  securityLevel: 'loose',
  flowchart: { curve: 'basis', nodeSpacing: 42, rankSpacing: 56 },
  themeVariables: {
    fontFamily: '-apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif',
    fontSize: '14px'
  }
});
