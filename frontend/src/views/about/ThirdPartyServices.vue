<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

const { t, locale } = useI18n()
const isNonChinese = computed(() => !locale.value.startsWith('zh'))

const rows = [
  {
    type: '学校相关系统',
    providers: '根据实际接入的学校认证、教务、图书馆、校园卡等系统而定',
    purpose: '校园认证、会话同步、校园数据查询',
    data: '校园账号凭证、会话信息、查询参数、查询结果',
    disable: '通常与对应校园功能绑定',
    crossBorder: '通常以相关系统实际部署为准',
    note: '属于核心校园功能依赖'
  },
  {
    type: '学信网、研招网',
    providers: '学信网（www.chsi.com.cn）、中国研究生招生信息网（yz.chsi.com.cn）',
    purpose: '四六级和考研成绩查询',
    data: '姓名、准考证号或考号；考研成绩查询另含证件号',
    disable: '可不使用该功能，改到官网查询',
    crossBorder: '中国内地的网站',
    note: '仅在您提交查询时发送'
  },
  {
    type: 'IP 归属地查询',
    providers: '优先使用服务端本地 IP 库；本地库不可用时可能使用 ip-api.com、ipwho.is',
    purpose: '记录发布内容时的 IP 归属地和网络运营商，用于安全和处理投诉',
    data: 'IP 地址；不附带账号或内容',
    disable: '不支持单独关闭；不发布内容就不会产生记录',
    crossBorder: '使用 ip-api.com、ipwho.is 时，IP 地址会发送到境外',
    note: '与 ip-api.com 之间的传输未加密'
  },
  {
    type: '邮件服务 / SMTP',
    providers: '根据实际部署选择的邮件服务商或自建邮件服务',
    purpose: '邮箱验证码、回执、通知',
    data: '邮箱地址、邮件内容、发送状态、发送记录',
    disable: '可根据部署选择是否启用',
    crossBorder: '视服务商区域和配置而定',
    note: '未启用则不会发生相应传输'
  },
  {
    type: '短信服务',
    providers: '腾讯云或阿里云，以实际启用的为准',
    purpose: '短信验证码、安全通知',
    data: '手机号、验证码发送记录、发送状态',
    disable: '可根据部署选择是否启用',
    crossBorder: '视服务商区域和配置而定',
    note: '以最小必要范围传输'
  },
  {
    type: '对象存储',
    providers: 'Cloudflare R2',
    purpose: '头像、图片、附件上传与访问',
    data: '文件内容、文件名、对象键、访问日志、必要的请求元数据',
    disable: '上传能力可按功能开关控制',
    crossBorder: '头像、图片等文件可能存放在中国内地以外',
    note: '不应将无关高敏信息一并上传'
  },
  {
    type: 'AI OCR / 验证码识别',
    providers: '境内服务商（如豆包、DeepSeek 等）及境外服务商（如 OpenAI、Gemini、Claude 等），以实际部署启用的服务为准',
    purpose: '验证码、数字或图片文字识别',
    data: '验证码图片、识别请求、必要的请求元数据',
    disable: '视配置而定',
    crossBorder: '仅发送验证码图片，不附带账号或其他个人信息；使用境外服务商时，图片会发送到境外',
    note: '演示环境可能使用境内或境外服务商；未启用时不发生传输'
  },
  {
    type: 'AI 内容翻译',
    providers: '境内服务商（如硅基流动），以实际部署启用的服务为准',
    purpose: '将公告、新闻、黄页、课程名称、消费记录中的商户与交易名称、社区内容及评论自动翻译为您选择的语言',
    data: '待翻译的文本本身；不附带您的账号、姓名、联系方式或校园账号凭证。用户自行写入帖子或评论正文的信息会随正文一并传输',
    disable: '界面语言为简体中文时不翻译您查看的内容；您发布的内容可能因其他用户使用外语界面而被翻译。平台可整体关闭',
    crossBorder: '使用境内服务商，不涉及向境外提供；如改用境外服务商，将另行告知并依法取得您的单独同意',
    note: '私信、昵称、成绩分数和消费金额不发送；译文由机器生成，仅供参考，以中文原文为准'
  },
  {
    type: '云服务器、数据库、缓存、日志、监控、备份',
    providers: '后端服务器：Microsoft Azure；网页托管：Cloudflare；数据库、缓存等：云服务商提供的托管服务',
    purpose: '服务运行、安全审计、故障排查、备份恢复',
    data: '账号数据、配置数据、运行日志、缓存数据、备份文件',
    disable: '通常不可完全关闭；可不登录或不提交个人信息',
    crossBorder: '后端服务器位于中国香港；数据库、缓存等数据可能存放在中国内地以外',
    note: '应结合权限控制、加密和脱敏措施'
  }
]
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <PageBar :title="t('about.menuThirdPartyServices')" @back="$router.back()" />

    <div class="subpage-body max-w-3xl mx-auto px-4 py-6">
      <div class="ui-panel rounded-xl bg-[var(--c-surface)] border border-[var(--c-border)] p-5 md:p-6">
        <div
          class="text-sm leading-7 text-[var(--c-text-2)] [&_p]:mb-3 [&_h3]:mt-7 [&_h3]:mb-3 [&_h3]:text-base [&_h3]:font-bold [&_h3]:text-[var(--c-text-primary)] [&_a]:text-[var(--c-primary)] [&_a]:underline [&_table]:mb-4 [&_table]:w-full [&_table]:border-collapse [&_table]:text-left [&_thead]:bg-[var(--c-bg)] [&_th]:border [&_th]:border-[var(--c-border)] [&_th]:px-3 [&_th]:py-2 [&_th]:text-xs [&_th]:font-semibold [&_th]:text-[var(--c-text-primary)] [&_td]:border [&_td]:border-[var(--c-border)] [&_td]:px-3 [&_td]:py-2 [&_td]:align-top [&_strong]:font-semibold">
          <div v-if="isNonChinese" class="policy-notice policy-notice--language px-4 py-3 mb-4 text-sm leading-relaxed">
            {{ t('about.chineseOnlyNotice') }}
          </div>

          <h3 class="!mt-0 text-center">《第三方服务清单》</h3>
          <p class="text-center">版本号：v2.2</p>
          <p class="text-center">发布日期：2026年4月25日</p>
          <p class="text-center">更新日期：2027年1月1日</p>
          <p class="text-center">生效日期：2027年1月1日</p>

          <div class="policy-notice policy-notice--neutral px-4 py-3 mb-5 text-sm leading-relaxed">
            <p class="!mb-2"><strong>说明：</strong>以下服务商为“可能包括”或“根据实际部署选择”的范围，不代表所有服务在每个版本、终端或部署环境中均已启用。</p>
            <p class="!mb-0"><strong>配套阅读：</strong>涉及个人信息处理时，请与 <router-link to="/policy/privacy">《隐私政策》</router-link> 一并阅读；涉及安全配置要求时，请同时参阅 <router-link to="/about/security">《安全说明》</router-link>。</p>
          </div>

          <div class="policy-table-scroll policy-table-scroll--wide">
            <table>
              <thead>
                <tr>
                  <th>服务类型</th>
                  <th>可能服务商</th>
                  <th>使用目的</th>
                  <th>涉及信息</th>
                  <th>是否可关闭</th>
                  <th>是否可能跨境或境外处理</th>
                  <th>备注</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in rows" :key="row.type">
                  <td>{{ row.type }}</td>
                  <td>{{ row.providers }}</td>
                  <td>{{ row.purpose }}</td>
                  <td>{{ row.data }}</td>
                  <td>{{ row.disable }}</td>
                  <td>{{ row.crossBorder }}</td>
                  <td>{{ row.note }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <h3>移动端与小程序端说明</h3>
          <p><strong>2.1</strong> 在移动应用或微信小程序端，除上述服务外，还可能集成必要的客户端能力（如本地存储、设备信息读取、图片上传等）。实际集成的第三方 SDK 清单（含 SDK 名称、提供方、处理目的、申请的权限及合规信息链接）以对应端的《隐私政策》及页面公示为准；本清单未列明的 SDK，不构成已集成或已启用的推定。</p>
          <p><strong>2.2</strong> 如后续新增第三方服务或 SDK，平台将更新本清单，并发布公告；依法需要单独同意的，会另行征求。</p>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.policy-table-scroll {
  max-width: 100%;
  margin-bottom: 1rem;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
}

.policy-table-scroll table {
  min-width: 680px;
  margin-bottom: 0;
}

.policy-table-scroll--wide table {
  min-width: 760px;
}
</style>
