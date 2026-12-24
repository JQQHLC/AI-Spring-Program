<template>
    <div class="ai-lab">
        <div class="page-header">
            <div>
                <h1>AI 能力中心</h1>
                <p>把 RAG 检索、情绪分析、危机识别、Agent 工具与周报能力单独跑给你看</p>
            </div>
            <div class="status">
                <el-tag :type="status.agentOnline ? 'success' : 'danger'" effect="dark">
                    智能层 {{ status.agentOnline ? '在线' : '离线' }}
                </el-tag>
                <el-tag type="info">索引 {{ status.indexedChunks }} 块</el-tag>
            </div>
        </div>

        <div class="stats">
            <div class="stat"><strong>6</strong><span>类情绪</span></div>
            <div class="stat"><strong>4</strong><span>级风险</span></div>
            <div class="stat"><strong>3</strong><span>个 Agent 工具</span></div>
            <div class="stat"><strong>50</strong><span>题评测集</span></div>
        </div>

        <div class="module-map">
            <div class="module"><strong>用户端</strong><span>首页 · AI 咨询 · 情绪日记 · 知识库</span></div>
            <div class="module"><strong>管理端</strong><span>数据看板 · 知识管理 · 咨询记录 · 情绪日志</span></div>
            <div class="module"><strong>智能层</strong><span>RAG · 情绪 · 危机 · LangGraph 周报 · 50 题评测</span></div>
        </div>

        <el-tabs v-model="activeTab" type="border-card">
            <!-- RAG -->
            <el-tab-pane label="RAG 检索" name="rag">
                <div class="panel">
                    <el-input v-model="ragQuery" placeholder="输入问题，例如：最近焦虑睡不着怎么办" @keyup.enter="runRag" />
                    <el-button type="primary" :loading="ragLoading" @click="runRag">检索知识库</el-button>
                </div>
                <div v-if="ragResult" class="result">
                    <div class="meta">
                        命中 {{ ragResult.references.length }} 篇 · 检索耗时 {{ ragResult.latencyMs }}ms
                    </div>
                    <el-card v-for="(ref, index) in ragResult.references" :key="ref.articleId" class="ref-card" shadow="never">
                        <div class="ref-title">
                            <span class="index">[{{ index + 1 }}]</span>
                            <span>{{ ref.title }}</span>
                            <el-tag size="small" type="success">{{ ref.categoryName }}</el-tag>
                            <span class="score">{{ (ref.score * 100).toFixed(1) }}%</span>
                        </div>
                        <div class="ref-snippet">{{ ref.snippet }}</div>
                    </el-card>
                    <el-collapse v-if="ragResult.context">
                        <el-collapse-item title="查看拼装进 Prompt 的上下文" name="context">
                            <pre class="context">{{ ragResult.context }}</pre>
                        </el-collapse-item>
                    </el-collapse>
                </div>
                <el-empty v-else description="输入问题后点击「检索知识库」，这里会展示 Top-K 片段、相似度和 Prompt 上下文" />
            </el-tab-pane>

            <!-- 情绪 -->
            <el-tab-pane label="情绪分析" name="emotion">
                <div class="panel">
                    <el-input v-model="emotionText" type="textarea" :rows="3"
                              placeholder="输入一段话，例如：我最近总是很焦虑，晚上也睡不好" />
                    <el-button type="primary" :loading="emotionLoading" @click="runEmotion">分析情绪</el-button>
                </div>
                <div v-if="emotionResult" class="result-card">
                    <div class="emotion-head">
                        <span class="emoji">{{ emotionResult.icon }}</span>
                        <div class="emotion-name">
                            <strong>{{ emotionResult.label }}</strong>
                            <span>情绪分 {{ emotionResult.emotionScore }} / 100</span>
                        </div>
                        <el-tag :type="riskTagType(emotionResult.riskLevel)">
                            {{ riskLabel(emotionResult.riskLevel) }}
                        </el-tag>
                    </div>
                    <p class="suggestion">{{ emotionResult.suggestion }}</p>
                    <div class="chips">
                        <el-tag v-for="keyword in emotionResult.keywords" :key="keyword" size="small" type="info">
                            {{ keyword }}
                        </el-tag>
                    </div>
                    <ul class="actions">
                        <li v-for="item in emotionResult.improvementSuggestions" :key="item">{{ item }}</li>
                    </ul>
                    <div class="source">分析来源：{{ emotionResult.source === 'llm' ? 'LLM 精修' : '规则引擎' }}</div>
                </div>
                <el-empty v-else description="输入一段话，查看情绪标签、评分、关键词与建议" />
            </el-tab-pane>

            <!-- 危机 -->
            <el-tab-pane label="危机识别" name="risk">
                <div class="panel">
                    <el-input v-model="riskText" type="textarea" :rows="3"
                              placeholder="输入待检测文本，例如：我真的不想活了，感觉撑不下去" />
                    <el-button type="danger" :loading="riskLoading" @click="runRisk">检测风险</el-button>
                </div>
                <div v-if="riskResult" class="result-card" :class="{ danger: riskResult.level >= 3 }">
                    <div class="emotion-head">
                        <span class="emoji">{{ riskResult.level >= 3 ? '🚨' : '🛡️' }}</span>
                        <div class="emotion-name">
                            <strong>风险等级 {{ riskResult.level }}</strong>
                            <span>{{ riskResult.description }}</span>
                        </div>
                        <el-tag :type="riskTagType(riskResult.level)">{{ riskLabel(riskResult.level) }}</el-tag>
                    </div>
                    <div class="chips">
                        <el-tag v-for="keyword in riskResult.keywords" :key="keyword" size="small" type="danger">
                            {{ keyword }}
                        </el-tag>
                    </div>
                    <el-alert v-if="riskResult.level >= 3" type="error" :closable="false" show-icon
                              title="高风险：请立即联系学校心理咨询中心，或拨打全国心理援助热线 12356" />
                </div>
                <el-empty v-else description="输入待检测文本，查看风险等级、命中关键词与建议" />
            </el-tab-pane>

            <!-- 工具 -->
            <el-tab-pane label="Agent 工具" name="tools">
                <el-alert type="info" :closable="false" show-icon
                          title="下面三个工具与对话中模型通过 Function Calling 调用的是同一套实现；这里可以单独验证每个工具的输出。" />
                <div class="tool-grid">
                    <el-card shadow="never" class="tool-card">
                        <div class="tool-title">searchKnowledge</div>
                        <p class="tool-desc">知识库检索，返回最相关的文章片段</p>
                        <el-input v-model="toolQuery" placeholder="例如：焦虑 失眠" />
                        <el-button type="primary" :loading="toolKnowledgeLoading" @click="runToolKnowledge">运行工具</el-button>
                        <pre v-if="toolKnowledgeOutput" class="tool-output">{{ toolKnowledgeOutput }}</pre>
                    </el-card>

                    <el-card shadow="never" class="tool-card">
                        <div class="tool-title">emotionTrend</div>
                        <p class="tool-desc">查询当前用户最近 N 天的情绪日记趋势</p>
                        <el-input-number v-model="trendDays" :min="1" :max="30" />
                        <el-button type="primary" :loading="toolTrendLoading" @click="runToolTrend">运行工具</el-button>
                        <pre v-if="toolTrendOutput" class="tool-output">{{ toolTrendOutput }}</pre>
                    </el-card>

                    <el-card shadow="never" class="tool-card">
                        <div class="tool-title">assessRisk</div>
                        <p class="tool-desc">评估一段文本的危机风险等级与处理建议</p>
                        <el-input v-model="toolRiskText" type="textarea" :rows="3" placeholder="例如：我不想活了" />
                        <el-button type="danger" :loading="toolRiskLoading" @click="runToolRisk">运行工具</el-button>
                        <pre v-if="toolRiskOutput" class="tool-output">{{ toolRiskOutput }}</pre>
                    </el-card>
                </div>
            </el-tab-pane>

            <!-- 周报 -->
            <el-tab-pane label="情绪周报" name="weekly">
                <div class="panel">
                    <el-select v-model="weeklyDays" style="width: 140px">
                        <el-option :value="7" label="最近 7 天" />
                        <el-option :value="14" label="最近 14 天" />
                        <el-option :value="30" label="最近 30 天" />
                    </el-select>
                    <el-button type="primary" :loading="weeklyLoading" @click="runWeekly">生成周报</el-button>
                </div>
                <div v-if="weeklyReport" class="result-card">
                    <p class="suggestion">{{ weeklyReport.summary }}</p>
                    <div class="weekly-block" v-if="weeklyReport.highlights && weeklyReport.highlights.length">
                        <h4>本周观察</h4>
                        <ul><li v-for="item in weeklyReport.highlights" :key="item">{{ item }}</li></ul>
                    </div>
                    <div class="weekly-block" v-if="weeklyReport.suggestions && weeklyReport.suggestions.length">
                        <h4>建议</h4>
                        <ul><li v-for="item in weeklyReport.suggestions" :key="item">{{ item }}</li></ul>
                    </div>
                    <div class="refs" v-if="weeklyReport.references && weeklyReport.references.length">
                        <span>参考资料：</span>
                        <el-tag v-for="ref in weeklyReport.references" :key="ref.articleId" size="small" type="success">
                            {{ ref.title }}
                        </el-tag>
                    </div>
                    <el-alert v-if="weeklyReport.riskLevel >= 2" type="warning" :closable="false" show-icon
                              title="检测到需要关注的情绪信号，建议联系学校心理咨询中心或拨打 12356" />
                    <div class="source">生成方式：{{ weeklyReport.generatedBy === 'llm' ? '大模型' : '规则模板' }}</div>
                </div>
                <el-empty v-else description="选择时间范围后点击「生成周报」，查看摘要、观察、建议与参考资料" />
            </el-tab-pane>
        </el-tabs>
    </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
    getAiStatus, ragSearch, analyzeEmotion, assessRisk,
    toolEmotionTrend, toolKnowledge, toolRisk, getWeeklyReport
} from '@/api/frontend'

const activeTab = ref('rag')
const status = ref({ agentOnline: false, indexedChunks: 0 })

const ragQuery = ref('最近总是焦虑、晚上睡不着怎么办')
const ragLoading = ref(false)
const ragResult = ref(null)

const emotionText = ref('我最近总是很焦虑，晚上也睡不好，感觉压力很大')
const emotionLoading = ref(false)
const emotionResult = ref(null)

const riskText = ref('我真的不想活了，感觉撑不下去')
const riskLoading = ref(false)
const riskResult = ref(null)

const toolQuery = ref('焦虑 失眠')
const toolKnowledgeLoading = ref(false)
const toolKnowledgeOutput = ref('')
const trendDays = ref(7)
const toolTrendLoading = ref(false)
const toolTrendOutput = ref('')
const toolRiskText = ref('我不想活了')
const toolRiskLoading = ref(false)
const toolRiskOutput = ref('')

const weeklyDays = ref(14)
const weeklyLoading = ref(false)
const weeklyReport = ref(null)

const riskLabel = (level) => ({ 0: '正常', 1: '关注', 2: '预警', 3: '危机' }[level] || '未知')
const riskTagType = (level) => (level >= 3 ? 'danger' : level === 2 ? 'warning' : level === 1 ? 'info' : 'success')

const loadStatus = async () => {
    try {
        status.value = await getAiStatus()
    } catch (e) {
        status.value = { agentOnline: false, indexedChunks: 0 }
    }
}

const runRag = async () => {
    if (!ragQuery.value.trim()) return ElMessage.warning('请输入检索问题')
    ragLoading.value = true
    try {
        ragResult.value = await ragSearch(ragQuery.value.trim(), 4)
    } finally {
        ragLoading.value = false
    }
}

const runEmotion = async () => {
    if (!emotionText.value.trim()) return ElMessage.warning('请输入一段文本')
    emotionLoading.value = true
    try {
        emotionResult.value = await analyzeEmotion(emotionText.value.trim())
    } finally {
        emotionLoading.value = false
    }
}

const runRisk = async () => {
    if (!riskText.value.trim()) return ElMessage.warning('请输入待检测文本')
    riskLoading.value = true
    try {
        riskResult.value = await assessRisk(riskText.value.trim())
    } finally {
        riskLoading.value = false
    }
}

const runToolKnowledge = async () => {
    if (!toolQuery.value.trim()) return ElMessage.warning('请输入检索关键词')
    toolKnowledgeLoading.value = true
    try {
        const result = await toolKnowledge(toolQuery.value.trim())
        toolKnowledgeOutput.value = result.output
    } finally {
        toolKnowledgeLoading.value = false
    }
}

const runToolTrend = async () => {
    toolTrendLoading.value = true
    try {
        const result = await toolEmotionTrend(trendDays.value)
        toolTrendOutput.value = result.output
    } finally {
        toolTrendLoading.value = false
    }
}

const runToolRisk = async () => {
    if (!toolRiskText.value.trim()) return ElMessage.warning('请输入待评估文本')
    toolRiskLoading.value = true
    try {
        const result = await toolRisk(toolRiskText.value.trim())
        toolRiskOutput.value = result.output
    } finally {
        toolRiskLoading.value = false
    }
}

const runWeekly = async () => {
    weeklyLoading.value = true
    try {
        weeklyReport.value = await getWeeklyReport(weeklyDays.value)
    } finally {
        weeklyLoading.value = false
    }
}

onMounted(() => {
    loadStatus()
    // 有登录态就自动跑一次检索，避免页面打开是空白的
    if (localStorage.getItem('token')) {
        runRag()
    }
})
</script>

<style scoped lang="scss">
.ai-lab {
    max-width: 1200px;
    margin: 0 auto;
    padding: 30px 20px 60px;

    :deep(.el-tabs__content) {
        min-height: 360px;
        padding: 20px;
    }

    .page-header {
        display: flex;
        justify-content: space-between;
        align-items: flex-start;
        margin-bottom: 20px;

        h1 {
            font-size: 28px;
            color: #1f2937;
            margin-bottom: 6px;
        }
        p {
            color: #6b7280;
        }
        .status {
            display: flex;
            gap: 10px;
        }
    }

    .stats {
        display: grid;
        grid-template-columns: repeat(4, 1fr);
        gap: 16px;
        margin-bottom: 20px;

        .stat {
            background: linear-gradient(135deg, #f0fdfa 0%, #ccfbf1 100%);
            border: 1px solid #99f6e4;
            border-radius: 12px;
            padding: 12px;
            text-align: center;

            strong {
                display: block;
                font-size: 24px;
                color: #0f766e;
            }
            span {
                color: #475569;
                font-size: 13px;
            }
        }
    }

    .module-map {
        display: grid;
        grid-template-columns: repeat(3, 1fr);
        gap: 12px;
        margin-bottom: 20px;

        .module {
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            border-radius: 10px;
            padding: 12px 14px;
            display: flex;
            flex-direction: column;
            gap: 4px;

            strong {
                color: #0f766e;
                font-size: 14px;
            }
            span {
                color: #64748b;
                font-size: 12px;
                line-height: 1.6;
            }
        }
    }

    .panel {
        display: flex;
        gap: 12px;
        align-items: flex-start;
        margin-bottom: 18px;
    }

    .result {
        margin-top: 10px;
    }
    .meta {
        color: #0f766e;
        font-size: 13px;
        margin-bottom: 10px;
    }

    .ref-card {
        margin-bottom: 10px;
        border-radius: 10px;
        .ref-title {
            display: flex;
            align-items: center;
            gap: 8px;
            font-weight: 600;
            color: #1f2937;
            .index {
                color: #0d9488;
            }
            .score {
                margin-left: auto;
                color: #0f766e;
                font-size: 13px;
            }
        }
        .ref-snippet {
            margin-top: 8px;
            color: #4b5563;
            font-size: 13px;
            line-height: 1.7;
            white-space: pre-wrap;
        }
    }

    .context {
        white-space: pre-wrap;
        font-size: 12px;
        color: #374151;
        background: #f9fafb;
        padding: 12px;
        border-radius: 8px;
    }

    .result-card {
        margin-top: 18px;
        padding: 18px;
        border: 1px solid #e5e7eb;
        border-radius: 12px;
        background: #fff;

        &.danger {
            border-color: #fca5a5;
            background: #fef2f2;
        }

        .emotion-head {
            display: flex;
            align-items: center;
            gap: 12px;

            .emoji {
                font-size: 36px;
            }
            .emotion-name {
                display: flex;
                flex-direction: column;
                gap: 4px;
                strong {
                    font-size: 20px;
                    color: #1f2937;
                }
                span {
                    color: #6b7280;
                    font-size: 13px;
                }
            }
        }
        .suggestion {
            margin-top: 14px;
            color: #374151;
            line-height: 1.8;
        }
        .chips {
            display: flex;
            flex-wrap: wrap;
            gap: 8px;
            margin-top: 12px;
        }
        .actions {
            margin-top: 12px;
            padding-left: 20px;
            color: #4b5563;
            li {
                line-height: 1.9;
            }
        }
        .source {
            margin-top: 12px;
            color: #9ca3af;
            font-size: 12px;
        }
    }

    .tool-grid {
        display: grid;
        grid-template-columns: repeat(3, 1fr);
        gap: 16px;
        margin-top: 16px;

        .tool-card {
            border-radius: 12px;
            .tool-title {
                font-family: monospace;
                font-weight: 700;
                color: #0f766e;
            }
            .tool-desc {
                color: #6b7280;
                font-size: 13px;
                margin: 6px 0 12px;
            }
            .el-button {
                margin-top: 10px;
            }
            .tool-output {
                margin-top: 12px;
                background: #f0fdfa;
                border-radius: 8px;
                padding: 10px;
                font-size: 12px;
                white-space: pre-wrap;
                color: #134e4a;
                max-height: 260px;
                overflow: auto;
            }
        }
    }

    .weekly-block {
        margin-top: 14px;
        h4 {
            color: #1f2937;
            margin-bottom: 6px;
        }
        ul {
            padding-left: 20px;
            color: #4b5563;
            li {
                line-height: 1.9;
            }
        }
    }
    .refs {
        margin-top: 14px;
        display: flex;
        flex-wrap: wrap;
        gap: 8px;
        align-items: center;
        color: #6b7280;
        font-size: 13px;
    }
}
</style>
