/**
 * 把 Blob 存成本地文件（避开浏览器对 a[download] 跨域下载的拦截）
 */
export function saveBlob(blob, filename) {
  if (!blob) return
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.style.display = 'none'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  setTimeout(() => URL.revokeObjectURL(url), 5000)
}

/** 生成带日期的文件名，例如 知识库文档列表_20261120.xlsx */
export function datedName(base, ext) {
  const d = new Date()
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${base}_${y}${m}${day}.${ext}`
}
