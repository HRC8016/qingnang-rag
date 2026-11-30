// 演示数据（P1 阶段先用 mock，P2 换成后端接口）
export const sources = [
  { id: 1, name: '我的工作区', slug: '7935b779-3c87-4e99-ac72-1e1d2fd997ea', docs: 6 },
  { id: 2, name: '高血压知识库', slug: 'a1ddc048-70aa-4666-aefb-06addc502c39', docs: 6 },
  { id: 3, name: '糖尿病知识库', slug: '0cc1fca1-f21e-49a8-93e2-7522501ca513', docs: 6 },
  { id: 4, name: '冠心病知识库', slug: 'c23fae9e-00e6-4fb6-ad0b-19ad5f03b7d2', docs: 6 }
]

const names = [
  '高血压中医辨证分型与治法总表.docx',
  '高血压常用方剂配伍速查.pdf',
  '高血压食疗与穴位调理方案.docx',
  '高血压危象识别与处理流程.docx',
  '高血压患者四季养生要点.docx',
  '高血压合并糖尿病用药注意.docx',
  '糖尿病中医病因病机分析.pdf',
  '糖尿病分期辨证与用药规律.docx',
  '糖尿病食疗方汇总_v2.docx',
  '糖尿病足中医外治方案.docx',
  '糖尿病周围神经病变调理.docx',
  '糖尿病患者运动处方.docx',
  '冠心病胸痹辨证要点.docx',
  '冠心病常用中成药说明书汇总.pdf',
  '胸痹心痛病中医诊疗方案.docx',
  '冠心病术后中医调护手册.docx',
  '冠心病心绞痛急救流程.docx',
  '冠心病合并高血压调治.docx',
  '慢性病患者饮食调护手册.pdf',
  '慢性病四季养生要点.docx',
  '中医药慢病知识库.txt',
  '常见慢病体质辨识量表.docx',
  '中医九种体质调理方案.docx',
  '慢病患者随访记录模板.docx'
]

const timeList = [
  '2026-06-24 16:11:10', '2026-06-24 16:11:10', '2026-06-24 16:11:10',
  '2026-06-20 09:32:41', '2026-06-18 14:07:22', '2026-06-15 10:25:36',
  '2026-06-24 16:11:10', '2026-06-12 11:03:18', '2026-06-10 15:48:09',
  '2026-06-08 08:56:47', '2026-06-05 17:20:33', '2026-06-02 09:14:52'
]

export const documents = names.map((name, i) => {
  const ext = name.split('.').pop()
  const pending = i >= 21
  return {
    id: i + 1,
    name,
    type: ext,
    size: Number((((i * 37 + 61) % 900) + 42.5).toFixed(2)),
    docStatus: pending ? (i === 22 ? '同步失败' : '待同步') : '同步成功',
    indexStatus: pending ? '未索引' : '已索引',
    lastSync: timeList[i % timeList.length],
    sourceId: (i % 4) + 1
  }
})

export const docStatusOptions = ['同步成功', '同步中', '同步失败', '待同步']
export const indexStatusOptions = ['已索引', '未索引']
