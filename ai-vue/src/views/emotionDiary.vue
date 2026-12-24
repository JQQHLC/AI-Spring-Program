<template>
    <div class="emotionDiary-container">
        <div class="header-section">
            <div class="header-content">
                <el-image :src="iconUrl" style="width: 60px;height: 60px"></el-image>
                <h1>情绪日志</h1>
            </div>
        </div>
        <div class="content">
            <!-- 情绪评分 -->
            <div class="diary-card">
                <div class="title">今日情绪评分</div>
                <div class="section">
                    <p>您今天的整体情绪状态如何？(1-10分)</p>
                    <div class="rate">
                        <el-rate
                            v-model="diaryForm.moodScore"
                            :texts="emotionStatus"
                            show-texts
                            :max="10"
                            size="large"
                        />
                    </div>
                </div>
            </div>
            <!-- 主要情绪 -->
            <div class="diary-card">
                <div class="title">主要情绪</div>
                <div class="emotion-grid">
                    <div v-for="emotion in emotionOptions" :key="emotion.name" class="emotion-card" :class="{'selected': emotion.name === diaryForm.dominantEmotion}" @click="selectEmotion(emotion.name)">
                        <el-image :src="emotion.url" style="width: 50px;height: 50px"></el-image>
                        <div class="emotion-name">{{emotion.name}}</div>
                    </div>
                </div>
            </div>
            <!-- 详细记录 -->
            <div class="diary-card">
                <div class="title">详细记录</div>
                <div class="detail-form">
                    <div class="form-group">
                        <div class="form-label">情绪触发因素</div>
                        <el-input v-model="diaryForm.emotionTriggers" placeholder="今天什么事情影响了您的情绪？" type="textarea" :rows="3" maxLength="1000" show-word-limit></el-input>
                    </div>
                     <div class="form-group">
                        <div class="form-label">今日感想</div>
                        <el-input v-model="diaryForm.diaryContent" placeholder="写下您今天的想法、感受或发生的有趣事情..." type="textarea" :rows="5" maxLength="2000" show-word-limit></el-input>
                    </div>
                    <!-- 生活指标 -->
                    <div class="life-indicators">
                        <div class="indicator-group">
                            <div class="form-label">睡眠质量</div>
                           <el-select v-model="diaryForm.sleepQuality" placeholder="请选择">
                                <el-option label="很差" :value="1"></el-option>
                                <el-option label="较差" :value="2"></el-option>
                                <el-option label="一般" :value="3"></el-option>
                                <el-option label="良好" :value="4"></el-option>
                                <el-option label="优秀" :value="5"></el-option>
                            </el-select>
                        </div>
                        <div class="indicator-group">
                            <div class="form-label">压力水平</div>
                            <el-select v-model="diaryForm.stressLevel" placeholder="请选择">
                                <el-option label="很低" :value="1"></el-option>
                                <el-option label="较低" :value="2"></el-option>
                                <el-option label="中等" :value="3"></el-option>
                                <el-option label="较高" :value="4"></el-option>
                                <el-option label="很高" :value="5"></el-option>
                            </el-select>
                        </div>
                    </div>
                    <div class="action-buttons">
                        <el-button  @click="resetForm">重置</el-button>
                        <el-button type="primary" @click="submit">提交记录</el-button>
                    </div>
                </div>
            </div>
            <!-- AI 周报 -->
            <div class="diary-card report-card">
                <div class="title">情绪周报</div>
                <p class="report-desc">根据最近 14 天的情绪日记，生成一份带知识库建议的周报。</p>
                <el-button type="primary" :loading="reportLoading" @click="generateReport">生成周报</el-button>
                <div v-if="report" class="report-result">
                    <div class="report-summary">{{ report.summary }}</div>
                    <div class="report-section" v-if="report.highlights && report.highlights.length">
                        <h4>本周观察</h4>
                        <ul>
                            <li v-for="(item, index) in report.highlights" :key="index">{{ item }}</li>
                        </ul>
                    </div>
                    <div class="report-section" v-if="report.suggestions && report.suggestions.length">
                        <h4>建议</h4>
                        <ul>
                            <li v-for="(item, index) in report.suggestions" :key="index">{{ item }}</li>
                        </ul>
                    </div>
                    <div class="report-refs" v-if="report.references && report.references.length">
                        <span>参考资料：</span>
                        <el-link v-for="ref in report.references" :key="ref.articleId" type="primary" @click="openArticle(ref.articleId)">
                            {{ ref.title }}
                        </el-link>
                    </div>
                    <div class="report-risk" v-if="report.riskLevel >= 2">
                        检测到需要关注的情绪信号，建议联系学校心理咨询中心或拨打 12356。
                    </div>
                    <div class="report-meta">
                        生成方式：{{ report.generatedBy === 'llm' ? '大模型' : '规则模板' }}
                    </div>
                </div>
            </div>
        </div>
    </div>
</template>
<script setup>
    import { dayjs, ElMessage } from 'element-plus'
    import { ref, reactive } from 'vue'
    import { useRouter } from 'vue-router'
    import { addEmotionDiary, getWeeklyReport } from '@/api/frontend'

    const router = useRouter()
    const report = ref(null)
    const reportLoading = ref(false)

    const generateReport = async () => {
        reportLoading.value = true
        try {
            report.value = await getWeeklyReport(14)
            ElMessage.success('周报生成成功')
        } catch (e) {
            ElMessage.error('周报生成失败，请确认智能服务已启动')
        } finally {
            reportLoading.value = false
        }
    }

    const openArticle = (articleId) => {
        if (articleId) {
            router.push(`/knowledge/article/${articleId}`)
        }
    }

    // 情绪评分
    const emotionStatus = ['绝望崩溃', '消沉抑郁', '焦虑烦躁', '低落不悦', '平静淡然', '轻松惬意', '愉悦舒心', '欢欣满足', '兴奋欣喜', '极致幸福']

    // 情绪选项
    const emotionOptions = [
        { name: '开心', url: new URL('@/assets/images/开心.png', import.meta.url).href },
        { name: '平静', url: new URL('@/assets/images/平静.png', import.meta.url).href },
        { name: '焦虑', url: new URL('@/assets/images/焦虑.png', import.meta.url).href },
        { name: '悲伤', url: new URL('@/assets/images/悲伤.png', import.meta.url).href },
        { name: '兴奋', url: new URL('@/assets/images/兴奋.png', import.meta.url).href },
        { name: '疲惫', url: new URL('@/assets/images/疲惫.png', import.meta.url).href },
        { name: '惊讶', url: new URL('@/assets/images/惊讶.png', import.meta.url).href },
        { name: '困惑', url: new URL('@/assets/images/困惑.png', import.meta.url).href },
    ]

    const selectEmotion = (emotion) => {
        diaryForm.dominantEmotion = emotion
    }

    const diaryForm = reactive({
        diaryDate: dayjs().format('YYYY-MM-DD'),
        moodScore: null,
        dominantEmotion: '',
        emotionTriggers: '',
        diaryContent: '',
        sleepQuality: null,
        stressLevel: null
    })

    const resetForm = () => {
        Object.assign(diaryForm, {
            diaryDate: dayjs().format('YYYY-MM-DD'),
            moodScore: null,
            dominantEmotion: '',
            emotionTriggers: '',
            diaryContent: '',
            sleepQuality: null,
            stressLevel: null
        })
    }

    const submit = () => {
        console.log(diaryForm)
        if (!diaryForm.moodScore) {
            ElMessage.error('请选择情绪评分')
            return
        }
        addEmotionDiary(diaryForm).then(() => {
            ElMessage.success('提交成功')
            resetForm()
        })
    }

    const iconUrl = new URL('@/assets/images/like.png', import.meta.url).href
</script>
<style lang="scss" scoped>
    .emotionDiary-container {
    background: linear-gradient(135deg, #fafbfc 0%, #f7f9fc 50%, #f2f6fa 100%);
    .header-section {
        background: linear-gradient(135deg, #7ED321 0%, #F5A623 100%);
        color: white;
        padding: 48px;
        .header-content {
            display: flex;
            align-items: center;
            gap: 12px;
        }
    }
    .content {
        margin: 0 auto;
        width: 980px;
        padding: 20px;
        .diary-card {
            margin-bottom: 20px;
            background: white;
            border-radius: 10px;
            padding: 20px;
            box-shadow: 0 4px 6px rgba(0, 0, 0, 0.05);
            .title {
                margin-bottom: 20px;
                font-size: 25px;
                font-weight: 600;
                color: #374151;
            }
            .section {
                margin-bottom: 20px;
                p {
                    font-size: 15px;
                    color: #6B7280;
                    margin-bottom: 15px;
                }
            }
            .emotion-grid {
                display: flex;
                flex-wrap: wrap;
                gap: 10px;
                .emotion-card {
                    padding: 15px;
                    border: 2px solid #E5E7EB;
                    border-radius: 15px;
                    text-align: center;
                    cursor: pointer;
                    background: #F9FAFB;
                    .emotion-name {
                        margin-top: 10px;
                        padding: 0 75px;
                        color: #374151;
                    }
                    &.selected {
                        border-color: #7ED321;
                        background: #F0FDF4;
                        transform: translateY(-3px);
                    }
                }
            }
            .detail-form {
                .form-label {
                    margin: 10px 0;
                    color: #374151;
                }
                .life-indicators {
                    display: flex;
                    gap: 20px;
                    .indicator-group {
                        flex: 1;
                    }
                }
                .action-buttons {
                    margin-top: 40px
                }
            }
        }
        .report-card {
            .report-desc {
                color: #6B7280;
                margin-bottom: 15px;
            }
            .report-result {
                margin-top: 20px;
                padding: 16px;
                background: #F9FAFB;
                border-radius: 8px;
            }
            .report-summary {
                color: #374151;
                line-height: 1.7;
            }
            .report-section {
                margin-top: 16px;
                h4 {
                    margin-bottom: 8px;
                    color: #374151;
                }
                ul {
                    padding-left: 20px;
                    li {
                        line-height: 1.8;
                        color: #4B5563;
                    }
                }
            }
            .report-refs {
                margin-top: 16px;
                display: flex;
                flex-wrap: wrap;
                gap: 10px;
                align-items: center;
                color: #6B7280;
            }
            .report-risk {
                margin-top: 16px;
                padding: 10px 12px;
                background: #FEF2F2;
                border: 1px solid #FCA5A5;
                color: #991B1B;
                border-radius: 8px;
            }
            .report-meta {
                margin-top: 12px;
                color: #9CA3AF;
                font-size: 12px;
            }
        }
    }
}
</style>
