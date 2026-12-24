<template>
    <div class="container">
        <div class="title">
            <div class="title-text">
                <h2>创建您的账户</h2>
                <p>请填写注册信息</p>
            </div>
        </div>
        <div class="form-container">
            <el-form label-position="top" :model="formData" :rules="rules" ref="submitFormRef">
                <el-form-item label="用户名" prop="username">
                    <el-input v-model="formData.username" placeholder="字母或数字，3-50 位" size="large" />
                </el-form-item>
                <el-form-item label="邮箱" prop="email">
                    <el-input v-model="formData.email" placeholder="请输入邮箱" size="large" />
                </el-form-item>
                <el-form-item label="昵称" prop="nickname">
                    <el-input v-model="formData.nickname" placeholder="请输入昵称(可选)" size="large" />
                </el-form-item>
                <el-form-item label="手机号" prop="phone">
                    <el-input v-model="formData.phone" placeholder="请输入手机号(可选)" size="large" />
                </el-form-item>
                <el-form-item label="密码" prop="password">
                    <el-input v-model="formData.password" placeholder="请输入密码" size="large" type="password" show-password />
                </el-form-item>
                <el-form-item label="确认密码" prop="confirmPassword">
                    <el-input v-model="formData.confirmPassword" placeholder="请再次输入密码" size="large" type="password" show-password />
                </el-form-item>
                <el-form-item>
                    <el-button class="btn" type="primary" size="large" @click="submitForm(submitFormRef)">注册</el-button>
                </el-form-item>
            </el-form>
        </div>
    </div>

</template>
<script setup>
import { ref, reactive } from 'vue'
import { register } from '@/api/frontend'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
const router = useRouter()
const formData = reactive({
    "username": "",
    "email": "",
    "nickname": "",
    "phone": "",
    "password": "",
    "confirmPassword": "",
    "gender": 0, // 性别
    "userType": 1 // 1为普通用户
})

const validateConfirmPassword = (rule, value, callback) => {
    if (!value) {
        callback(new Error("请再次输入密码"))
    } else if (value !== formData.password) {
        callback(new Error("两次输入的密码不一致"))
    } else {
        callback()
    }
}

const rules = reactive({
    "username": [
        { required: true, message: "请输入用户名", trigger: "blur" },
        { pattern: /^[a-zA-Z0-9]{3,50}$/, message: "用户名只能包含字母和数字，长度 3-50 位", trigger: "blur" }
    ],
    "email": [
        { required: true, message: "请输入邮箱", trigger: "blur" },
        { type: "email", message: "邮箱格式不正确", trigger: "blur" }
    ],
    "phone": [
        { pattern: /^$|^1[3-9]\d{9}$/, message: "手机号格式不正确", trigger: "blur" }
    ],
    "password": [
        { required: true, message: "请输入密码", trigger: "blur" },
        { min: 6, max: 50, message: "密码长度 6-50 位", trigger: "blur" }
    ],
    "confirmPassword": [
        { required: true, message: "请再次输入密码", trigger: "blur" },
        { validator: validateConfirmPassword, trigger: "blur" }
    ]
})

// 表单提交

const submitFormRef = ref(null)
const submitForm = async (formEl) => {
    if (!formEl) return
    formEl.validate(async (valid) => {
        if (!valid) return
        try {
            // 拦截器已把统一响应解包，这里拿到的就是注册成功的用户信息
            await register(formData)
            ElMessage.success('注册成功')
            router.push('/auth/login')
        } catch (e) {
            // 失败提示由 request.js 拦截器统一弹出（如“用户名已存在”），这里不再重复提示
        }
    })
}
</script>

<style scoped lang="scss">.container {
    width: 384px;
    .flex-box {
        display: flex;
        align-items: center;
    }
    .title {
        .title-text {
            text-align: center;
            h2 {
                font-size: 36px;
                margin-bottom: 10px;
            }
            p {
                font-size: 18px;
                color: #6b7280;
            }
        }
    }
    .form-container {
        margin-top: 30px;
        .btn {
            margin-top: 40px;
            width: 100%;
        }
        .footer {
            padding: 30px;
            text-align: center;
        }
    }
}
</style>
