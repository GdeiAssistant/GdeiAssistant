<script setup>
import PageBar from '@/components/ui/PageBar.vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

const { t, locale } = useI18n()
const isNonChinese = computed(() => !locale.value.startsWith('zh'))

const sensitiveInfoRows = [
  {
    type: '校园账号、密码、验证码、登录状态、会话令牌',
    scenario: '校园统一认证、快速认证、会话同步、异常登录排查',
    sensitive: '通常是',
    necessity: '校园认证与相关查询功能通常必需',
    control: '可拒绝保存；拒绝后相关快速认证或部分查询功能可能不可用，可申请删除或停止使用'
  },
  {
    type: '成绩、课表、考试、校园卡消费、图书借阅等校园数据',
    scenario: '学习生活查询、缓存展示、问题排查',
    sensitive: '可能是',
    necessity: '在您主动查询时处理；开启“缓存我的教务数据”后，系统可能定期自动查询',
    control: '可停止继续查询；历史记录、审计或争议处理所需部分信息可能无法立即删除'
  },
  {
    type: '手机号、邮箱、验证码',
    scenario: '绑定、验证、安全提醒、通知',
    sensitive: '可能是',
    necessity: '绑定与验证功能通常必需',
    control: '可解绑或申请删除；法律法规、安全审计或纠纷处理所需信息可能继续保留'
  },
  {
    type: '头像、图片、昵称、主页信息',
    scenario: '资料展示、社区发布、投诉处理',
    sensitive: '视内容而定',
    necessity: '资料展示与图片上传功能所必需',
    control: '可修改、删除或关闭公开范围；已被他人合法获取的副本不受平台单方控制'
  },
  {
    type: '二手交易信息、联系方式',
    scenario: '发布、搜索、沟通、纠纷处理',
    sensitive: '可能是',
    necessity: '交易信息发布通常必需',
    control: '可删除或下架；涉及投诉、风控或纠纷的记录可能在必要期限内保留'
  },
  {
    type: '失物招领信息、证件/学生卡/照片',
    scenario: '发布、认领核验、防冒领、投诉处理',
    sensitive: '通常是',
    necessity: '相关场景功能通常必需',
    control: '可删除或申请遮盖；涉及权属争议、投诉或安全事项的记录可能继续保留'
  },
  {
    type: '快递取件码、地址、收件人、联系方式',
    scenario: '订单发布、履约沟通、异常处理',
    sensitive: '通常是',
    necessity: '相关场景功能通常必需',
    control: '可在完成后删除或申请处理；涉及审计、纠纷或安全事项的部分记录可能继续保留'
  },
  {
    type: '安全日志、登录记录、设备和网络信息',
    scenario: '风险识别、故障排查、审计追溯',
    sensitive: '可能是',
    necessity: '平台安全运行通常必需',
    control: '一般不支持立即逐条删除；可依法申请查阅、更正或说明'
  },
  {
    type: '姓名、证件号、准考证号或考号',
    scenario: '您主动使用考研成绩或四六级成绩查询时，向研招网、学信网提交查询',
    sensitive: '证件号按敏感个人信息保护',
    necessity: '对应查询必需；泄露可能导致身份被冒用',
    control: '可不使用该功能，改到官网查询；平台不保存证件号，四六级准考证号仅在您选择保存时保存'
  },
  {
    type: 'IP 地址、归属地、网络运营商',
    scenario: '发布社区、二手、失物、快递代取等内容时记录，用于安全和处理投诉',
    sensitive: '可能是',
    necessity: '发布内容时必需',
    control: '不支持单独关闭；注销账号时删除，也可申请查阅或删除'
  },
  {
    type: '私信文字和图片、关注和拉黑关系',
    scenario: '与其他用户聊天、关注和限制联系',
    sensitive: '视内容而定',
    necessity: '使用对应功能时必需',
    control: '可设置谁能给您发私信；私信没有端到端加密，发出后不能撤回，您注销后对方仍可查看'
  },
  {
    type: '真实姓名、性别、年级、院系、家乡、QQ、微信、语音',
    scenario: '您在表白墙、卖室友、树洞等功能中主动填写或上传',
    sensitive: '视内容而定',
    necessity: '部分为选填；填写后按功能规则向其他用户展示',
    control: '可不填写；发布后可删除或隐藏'
  },
  {
    type: '校园卡充值金额和记录、设备标识的摘要',
    scenario: '校园卡充值、防止重复提交和核对问题',
    sensitive: '可能是',
    necessity: '充值时必需',
    control: '可不使用；支付在学校支付页面和支付宝完成，平台不处理支付密码'
  },
  {
    type: '反馈、举报和申诉内容及附件',
    scenario: '处理您的问题；启用邮件时会连同账号名发送到运营邮箱',
    sensitive: '视内容而定',
    necessity: '处理反馈和举报时必需',
    control: '请勿填写无关的个人信息'
  }
]

const thirdPartyRows = [
  {
    type: '学校相关系统',
    providers: '根据实际接入的学校认证、教务、图书馆、校园卡等系统而定',
    purpose: '校园认证、会话同步、校园数据查询',
    data: '校园账号凭证、会话信息、查询参数、查询结果',
    disable: '相关功能通常不可单独关闭；可停止使用对应功能或申请删除已保存凭证',
    crossBorder: '通常以相关系统实际部署为准',
    note: '属于实现校园功能的核心依赖'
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
    purpose: '邮箱验证码、反馈回执、通知',
    data: '邮箱地址、邮件内容、发送状态、发送记录',
    disable: '邮箱功能可不启用；启用后可解绑',
    crossBorder: '视服务商区域、节点和配置而定',
    note: '不代表平台一定启用全部邮件能力'
  },
  {
    type: '短信服务',
    providers: '腾讯云或阿里云，以实际启用的为准',
    purpose: '短信验证码、安全通知',
    data: '手机号、区号、验证码发送记录、发送状态',
    disable: '短信能力可根据部署选择启用或关闭',
    crossBorder: '视服务商区域、节点和配置而定',
    note: '如未启用短信能力，相应场景不会发生传输'
  },
  {
    type: '对象存储',
    providers: 'Cloudflare R2',
    purpose: '头像、图片、附件上传与访问',
    data: '文件内容、文件名、对象键、访问日志、请求元数据',
    disable: '上传能力可按场景关闭；关闭后相关图片/附件功能不可用',
    crossBorder: '头像、图片等文件可能存放在中国内地以外',
    note: '平台仅上传实现功能所必需的内容'
  },
  {
    type: 'AI OCR / 验证码识别服务',
    providers: '境内服务商（如豆包、DeepSeek 等）及境外服务商（如 OpenAI、Gemini、Claude 等），以实际部署启用的服务为准',
    purpose: '验证码、数字或图片文字识别',
    data: '验证码图片、识别请求、必要的请求元数据',
    disable: '视配置而定；未启用时不发生该类传输',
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
    note: '平台通常会通过访问控制、加密或脱敏降低风险'
  }
]

const retentionRows = [
  {
    type: '账号资料',
    duration: '账号存续期间或为实现功能所必需的期限内',
    deletion: '账号注销、字段删除、匿名化或去标识化处理',
    exception: '法律法规、审计、安全或争议处理另有要求的除外'
  },
  {
    type: '登录令牌',
    duration: '通常保存至主动退出、令牌失效、设备清理或安全策略要求失效时',
    deletion: '令牌过期、吊销、覆盖或清理本地数据',
    exception: '安全日志与审计记录可能继续保留'
  },
  {
    type: '校园账号凭证',
    duration: '登录期间加密暂存，最长约一小时；您同意保存的，保存至撤回授权、删除凭证或注销账号',
    deletion: '撤回授权、删除凭证或注销账号后删除；仅关闭快速认证时停止使用但不删除',
    exception: '法律法规、安全审计或风险处置需要保留的例外除外'
  },
  {
    type: '校园查询结果',
    duration: '按缓存策略、用户主动操作和功能需要确定',
    deletion: '超期清理、覆盖更新、匿名化或用户申请删除',
    exception: '纠纷处理、安全审计或法律要求留存的部分记录除外'
  },
  {
    type: '头像 / 图片 / 附件',
    duration: '内容有效期内或直至用户删除、替换、注销或平台处置',
    deletion: '删除对象、断开访问、匿名化引用',
    exception: '已被他人合法获取的副本、缓存或依法需保留的记录除外'
  },
  {
    type: '社区内容',
    duration: '用户发布期间及必要的投诉处理期内',
    deletion: '您删除后不再展示，需要彻底清除的可提出申请；注销账号后以代号代替账号名',
    exception: '涉及投诉举报、侵权处理、违法线索或安全事件时可延长保存'
  },
  {
    type: 'AI 内容翻译缓存',
    duration: '通常不超过三十天，到期自动失效',
    deletion: '缓存到期自动清除；缓存不含账号身份',
    exception: '原文删除后译文不再展示，缓存副本于到期时清除'
  },
  {
    type: '二手交易、快递代取、失物招领记录',
    duration: '发布期间及账号存续期间；完成后用于处理纠纷',
    deletion: '您可以删除或申请处理；注销账号时清除其中的联系方式、地址和取件码，并以代号代替账号名',
    exception: '涉及投诉、退款、纠纷、安全或法律要求时可在必要范围内延长保存'
  },
  {
    type: '投诉举报记录',
    duration: '处理完成后在合理期限内保存',
    deletion: '删除、归档、匿名化',
    exception: '涉及诉讼、仲裁、行政处理或安全事件时可继续留存'
  },
  {
    type: '安全日志',
    duration: '网络日志不少于六个月；发布内容的 IP 记录保存至注销账号或申请删除',
    deletion: '删除或去标识化',
    exception: '发生安全事件、合规调查或法律要求时可能延长'
  },
  {
    type: '数据导出文件',
    duration: '下载链接有效期 90 分钟',
    deletion: '链接到期自动失效；文件可联系我们删除',
    exception: '法律法规或审计要求另有规定的除外'
  },
  {
    type: '校园卡充值记录、举报和处罚记录、注销记录',
    duration: '注销账号后仍会保留，用于核对资金、处理投诉和防止滥用',
    deletion: '不再需要时删除，您也可以提出申请',
    exception: '注销记录包含原账号名与代号的对应关系，仅供内部处理使用'
  }
]
</script>

<template>
  <div class="subpage min-h-screen bg-[var(--c-bg)]">
    <PageBar :title="t('about.privacyPolicyTitle')" @back="$router.back()" />

    <div class="subpage-body max-w-3xl mx-auto px-4 py-6">
      <div class="ui-panel rounded-xl bg-[var(--c-surface)] border border-[var(--c-border)] p-5 md:p-6">
        <div
          class="text-sm leading-7 text-[var(--c-text-2)] [&_p]:mb-3 [&_h3]:mt-7 [&_h3]:mb-3 [&_h3]:text-base [&_h3]:font-bold [&_h3]:text-[var(--c-text-primary)] [&_h4]:mt-5 [&_h4]:mb-2 [&_h4]:text-sm [&_h4]:font-semibold [&_h4]:text-[var(--c-text-primary)] [&_ul]:mb-3 [&_ul]:list-disc [&_ul]:pl-5 [&_ol]:mb-3 [&_ol]:list-decimal [&_ol]:pl-5 [&_li]:mb-2 [&_a]:text-[var(--c-primary)] [&_a]:underline [&_table]:mb-4 [&_table]:w-full [&_table]:border-collapse [&_table]:text-left [&_table]:align-top [&_thead]:bg-[var(--c-bg)] [&_th]:border [&_th]:border-[var(--c-border)] [&_th]:px-3 [&_th]:py-2 [&_th]:text-xs [&_th]:font-semibold [&_th]:text-[var(--c-text-primary)] [&_td]:border [&_td]:border-[var(--c-border)] [&_td]:px-3 [&_td]:py-2 [&_td]:align-top [&_strong]:font-semibold">
          <div v-if="isNonChinese" class="policy-notice policy-notice--language px-4 py-3 mb-4 text-sm leading-relaxed">
            {{ t('about.chineseOnlyNotice') }}
          </div>

          <h3 class="!mt-0 text-center">《广东二师助手隐私政策》</h3>
          <p class="text-center">版本号：v2.2</p>
          <p class="text-center">发布日期：2026年2月17日</p>
          <p class="text-center">更新日期：2027年1月1日</p>
          <p class="text-center">生效日期：2027年1月1日</p>

          <div class="policy-notice policy-notice--important px-4 py-3 mb-5 text-sm leading-relaxed">
            <p class="!mb-2"><strong>个人信息处理者与联系渠道：</strong>本服务由 GdeiAssistant（广东二师助手）开源项目维护者运营，当前线上站点用于功能演示和试用，与学校没有隶属或合作关系。联系邮箱：<a href="mailto:private@gdeiassistant.cn">private@gdeiassistant.cn</a>，也可使用站内「帮助与反馈」。他人自行部署本项目源代码的站点由其部署者负责，不适用本政策。</p>
            <p class="!mb-2"><strong>重要提示：</strong>本政策重点说明校园账号凭证、校园数据查询、社区发布、交易/快递代取/失物招领信息、第三方服务以及用户权利与操作路径。登录时，您需先主动勾选同意《用户协议》和本政策；是否保存校园账号密码属于独立可选授权，不与登录绑定。</p>
            <p class="!mb-2"><strong>本次修订说明与历史版本：</strong>本次修订新增“AI 内容翻译”说明，并补充了校园密码的暂存时间、自动查询、IP 地址、证件号、私信、数据存放地点、保存期限和注销后的处理方式，自 2027 年 1 月 1 日起适用。历史版本可通过开源仓库发布记录（Release / Commit History）查阅。</p>
            <p class="!mb-0"><strong>重大变化提示：</strong>处理目的、方式或信息种类发生变化时，我们会发布公告写明变更内容，您下次登录时需要重新勾选同意；依法需要单独同意的，会在对应功能中另行征求。</p>
          </div>

          <p><strong>本政策适用于您访问、注册、登录、使用广东二师助手及相关网站、应用程序、小程序、接口和社区功能时，平台对个人信息的收集、使用、存储、共享、公开、保护和管理方式。</strong></p>
          <p><strong>广东二师助手为校园助手类服务，不代表学校官方系统。与学校官方系统、学校官方通知或相关部门说明不一致时，以学校官方系统、官方通知或相关部门说明为准。</strong></p>

          <h3>第一条 我们如何处理您的个人信息</h3>
          <p><strong>1.1</strong> 我们会在实现功能所必需的范围内处理您的个人信息，处理场景包括但不限于：账号注册与登录、校园身份认证、课表/成绩/考试（含四六级成绩）/校园卡/图书馆/体测等查询、手机号或邮箱绑定、头像与图片上传、社区内容发布（含动态、话题、树洞、校园交友/表白、约拍等场景）、二手交易、失物招领、快递代取、投诉举报、帮助与反馈、数据导出、账号注销、安全运行与日志审计，以及平台后续经告知并取得必要授权后新增的功能场景。平台暂未开通实名认证。使用考研成绩查询时，您填写的姓名、证件号和考号会发送给研招网用于查询，平台不保存证件号。</p>
          <p><strong>1.2</strong> 本政策中“个人信息”“敏感个人信息”“处理”“匿名化”“去标识化”“自动化决策”等术语的含义，与《中华人民共和国个人信息保护法》及相关国家标准的现行规定一致；本政策未另行定义的术语，按照前述规定解释。</p>
          <p><strong>1.3</strong> 我们遵循合法、正当、必要、诚信原则，在实现功能、保障安全、处理投诉纠纷、履行法律义务和改进产品所必需的范围内处理您的个人信息。</p>
          <p><strong>1.4</strong> 如某项功能另有单独授权页、隐私提示或专项规则，该等说明在对应场景中优先适用。</p>

          <h3>第二条 校园账号凭证与模拟登录</h3>
          <p><strong>2.1 收集的信息类型。</strong> 为实现校园统一认证、快速认证、课表/成绩/考试/校园卡/图书馆等查询、服务端会话同步和异常登录排查，我们可能处理校园账号、密码、验证码、登录状态、会话令牌、查询参数和查询结果。</p>
          <p><strong>2.2 使用目的。</strong> 相关信息仅用于：校园身份认证、快速认证、会话同步、按您的主动请求向学校相关系统发起查询，以及识别异常登录、重复登录、接口滥用和安全风险。平台不会将校园账号凭证用于上述目的之外的用途，也不会将其用于用户画像或营销推广。如果您开启了“缓存我的教务数据”，系统可能定期使用已保存的凭证自动查询成绩和课表并更新缓存；您可以在“隐私设置”中关闭。</p>
          <p><strong>2.3 处理方式。</strong> 校园数据查询系平台根据您的指示和授权代您执行；平台不代表学校官方系统，学校官方系统数据及官方通知以学校官方渠道为准。</p>
          <p><strong>2.4 处理方式与单独同意。</strong> 校园账号密码属于敏感个人信息。您登录后，为了在本次登录期间代您查询学校系统，密码会以加密方式暂存在服务端会话缓存中，最长约一小时，到期自动清除。只有在您另行勾选同意后，我们才会把密码加密保存到数据库，用于快速认证和您开启的教务数据缓存；不勾选不影响登录。密码一旦泄露，可能导致校园账号被他人使用，请谨慎决定是否保存。</p>
          <p><strong>2.5 保存期限。</strong> 您同意保存的校园密码，保存至您撤回授权、删除凭证或注销账号。仅关闭快速认证时，平台停止使用已保存的密码，但不会自动删除。</p>
          <p><strong>2.6 用户选择权与操作路径。</strong> 您可以拒绝保存校园凭证，仍可正常登录。关闭快速认证、撤回授权和删除已保存的密码，请前往“设置 - 校园凭证管理”。删除后，快速认证和教务数据缓存将无法使用，重新登录后仍可查询。</p>

          <h3>第三条 敏感个人信息处理说明</h3>
          <p><strong>3.1</strong> 平台处理的部分信息可能属于敏感个人信息或具有较高隐私风险。我们会结合功能必要性、风险等级、处理场景和法律要求采取更严格的控制措施。<strong>其中：校园账号密码的长期保存以您的单独同意为前提（见第二条 2.4）；考研成绩查询会处理证件号，您可以改到官网查询。</strong></p>
          <div class="policy-table-scroll">
            <table>
              <thead>
                <tr>
                  <th>信息类型</th>
                  <th>使用场景</th>
                  <th>是否可能属于敏感个人信息</th>
                  <th>必要性</th>
                  <th>用户可否拒绝或删除</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in sensitiveInfoRows" :key="row.type">
                  <td>{{ row.type }}</td>
                  <td>{{ row.scenario }}</td>
                  <td>{{ row.sensitive }}</td>
                  <td>{{ row.necessity }}</td>
                  <td>{{ row.control }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <h3>第四条 第三方服务清单</h3>
          <p><strong>4.1</strong> 为实现校园认证、消息发送、图片上传、验证码识别、内容翻译、服务部署、安全审计和故障排查，平台可能根据实际部署选择第三方服务。是否启用、启用哪些服务以及是否发生跨境或境外处理，通常取决于实际部署、服务商区域和配置。</p>
          <p><strong>4.2</strong> 详细清单可进一步参阅 <router-link to="/policy/third-party-services">《第三方服务清单》</router-link>。</p>
          <p><strong>4.3 数据存放地点。</strong> 本站点的后端服务器位于中国香港（Microsoft Azure），网页和图片存储由 Cloudflare 提供，数据库、缓存等使用云服务商的托管服务，数据可能存放在中国内地以外。您登录、查询或发布内容时，相应信息会传输到这些地点，仅用于运行本服务。如果您不希望信息在中国内地以外处理，请不要登录或提交个人信息。查阅、更正、删除等请求可发送至 <a href="mailto:private@gdeiassistant.cn">private@gdeiassistant.cn</a>。</p>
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
                <tr v-for="row in thirdPartyRows" :key="row.type">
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

          <h3>第五条 个人信息共享、委托处理与公开展示</h3>
          <p><strong>5.1</strong> 我们不会出售您的个人信息。</p>
          <p><strong>5.2</strong> 在实现校园查询、消息发送、对象存储上传、AI OCR 识别、AI 内容翻译、服务部署、安全审计、投诉处理或法律合规所必需的范围内，我们可能委托第三方处理、向第三方提供或与第三方共享必要信息。我们区分以下三类情形处理：</p>
          <ul>
            <li><strong>受托处理：</strong>如对象存储、短信通道、邮件服务、AI 内容翻译、云基础设施等，受托方仅按照我们的指示处理信息，不得用于自身目的；</li>
            <li><strong>代您访问学校系统：</strong>平台按您的指示把账号凭证和查询参数提交给学校相关系统并取回结果。学校系统由学校独立管理，平台与学校之间没有共同处理约定；</li>
            <li><strong>独立向其提供：</strong>如依法向行政、司法机关提供，或依本政策 5.4 条向争议相对方提供必要记录。</li>
          </ul>
          <p>具体第三方类型、涉及信息与跨境情况见第四条及 <router-link to="/policy/third-party-services">《第三方服务清单》</router-link>。</p>
          <p><strong>5.3</strong> 当您在社区（含动态、话题、树洞、校园交友/表白、约拍）、二手交易、失物招领或快递代取场景中主动发布内容时，昵称、头像、标题、描述、价格、地点、图片、联系方式等必要信息可能依产品逻辑向其他用户展示；请避免公开不必要的敏感信息，交友和约拍场景请特别注意肖像与行踪信息安全。</p>
          <p><strong>5.4</strong> 如涉及投诉举报、侵权主张、争议处理、网络安全事件、学校管理事项或行政、司法机关依法提出的要求，平台可能在必要范围内提供相关记录、日志、页面快照、联系信息和处理材料。</p>
          <p><strong>5.5</strong> 当其他用户使用英语、日语或韩语界面浏览时，平台可能将您主动发布的标题、正文和评论发送给 AI 翻译服务商，并向该用户展示机器译文。平台仅发送待翻译的文本，不附带您的账号身份；私信内容不会用于翻译。请勿在帖子或评论中填写证件号、取件码等敏感信息。</p>

          <h3>第六条 个人信息保存期限</h3>
          <p><strong>6.1</strong> 我们仅在实现处理目的所必需的最短期限内保存个人信息。超过保存期限后，我们会根据适用法律和实际情况进行删除、匿名化、去标识化、限制处理或归档脱敏。</p>
          <div class="policy-table-scroll">
            <table>
              <thead>
                <tr>
                  <th>信息类型</th>
                  <th>保存期限</th>
                  <th>删除或匿名化方式</th>
                  <th>例外情况</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in retentionRows" :key="row.type">
                  <td>{{ row.type }}</td>
                  <td>{{ row.duration }}</td>
                  <td>{{ row.deletion }}</td>
                  <td>{{ row.exception }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <h3>第七条 您的权利与操作路径</h3>
          <p><strong>7.1</strong> 在符合法律法规规定的前提下，您可以申请查询、更正、补充、删除个人信息，关闭快速认证或申请删除校园凭证，撤回部分授权，注销账号，删除发布内容，申请导出个人信息，以及投诉举报或联系平台处理隐私问题。</p>
          <p><strong>7.2</strong> 操作路径：撤回授权、删除校园密码，前往“设置 - 校园凭证管理”；公开范围和教务缓存，前往“隐私设置”；导出数据，使用“下载用户数据”；注销，使用“注销账号”；其他查阅、更正、删除请求，使用“帮助与反馈”或发送邮件至 <a href="mailto:private@gdeiassistant.cn">private@gdeiassistant.cn</a>。</p>
          <p><strong>7.3</strong> 为保障账号与信息安全，平台在处理您的申请前，可能要求核验身份、补充必要材料或说明具体请求范围。</p>
          <p><strong>7.4</strong> 撤回同意不影响撤回前基于您同意已经开展的处理活动的合法性；对依法必须留存的信息、涉及安全审计或纠纷处理的记录，平台可能无法立即删除。</p>
          <p><strong>7.5 注销后的处理。</strong> 注销后，个人资料、头像、绑定的手机号和邮箱、已保存的校园密码、关注和拉黑关系、发布内容的 IP 记录将被删除；二手、失物和快递代取记录中的联系方式、地址和取件码将被清除。已发布的内容、评论和点赞会保留，但以代号代替您的账号名；内容正文和图片中由您自行写入的信息不会自动清除，请在注销前自行删除。</p>

          <h3>第八条 未成年人 / 儿童个人信息保护</h3>
          <p><strong>8.1</strong> 本服务主要面向高校在校用户及相关校园用户，不主动面向不满十四周岁的儿童提供服务。</p>
          <p><strong>8.2</strong> 未满十四周岁的用户，不应在未取得监护人同意的情况下注册、登录、绑定账号、发布内容或提交个人信息；如平台发现或收到有效通知确认收集了不满十四周岁儿童的个人信息，将在合理范围内删除、限制处理或要求补充监护人同意。</p>
          <p><strong>8.3</strong> 已满十四周岁不满十八周岁的用户，请在监护人指导下使用。表白墙、卖室友、约拍和与陌生人私信等功能，请未成年人不要使用。需要查阅或删除个人信息的，您或监护人可以通过本政策的联系方式提出。</p>
          <p><strong>8.4</strong> 未成年人（无论是否已满十四周岁）在发布联系方式、证件、地址、取件码、照片等信息时，应特别谨慎。</p>

          <h3>第九条 个人信息保护影响评估与安全措施</h3>
          <p><strong>9.1</strong> 对敏感个人信息、第三方提供、公开展示、自动化处理、委托处理、跨境或可能影响个人权益的处理活动，平台将根据适用规则开展必要评估、记录、整改和改进。</p>
          <p><strong>9.2</strong> 平台会结合实际部署采用访问控制、最小必要、加密、脱敏、日志审计、备份恢复、异常监测和权限管理等措施保护您的个人信息，但互联网并非绝对安全环境，任何措施都无法保证百分之百安全。</p>
          <p><strong>9.3</strong> 如发生或可能发生个人信息安全事件，平台将根据适用法律采取补救措施，并在需要时以合理方式向您告知。</p>

          <h3>第十条 政策更新</h3>
          <p><strong>10.1</strong> 平台可根据法律法规、监管要求、学校系统变化、产品能力、第三方服务、个人信息处理方式或安全措施变化，对本政策进行更新。</p>
          <p><strong>10.2</strong> 本次修订内容自 2027 年 1 月 1 日起适用。</p>
          <p><strong>10.3</strong> 重大变化的提示方式见本政策开头的说明。</p>

          <h3>第十一条 联系与反馈</h3>
          <p><strong>11.1</strong> 如您对本政策、个人信息处理、校园凭证、账号安全、投诉举报或删除申请有疑问，可通过应用内“帮助与反馈”联系平台，或发送邮件至隐私专用邮箱：<a href="mailto:private@gdeiassistant.cn">private@gdeiassistant.cn</a>。</p>
          <p><strong>11.2</strong> 个人信息保护事项由项目维护者负责，请通过上述邮箱或“帮助与反馈”联系。</p>
          <p><strong>11.3</strong> 一般情况下，平台将在十五个工作日内对您的个人信息权利请求或隐私投诉予以响应和处理；情形复杂需延长的，将向您说明理由和预期时限。</p>
          <p><strong>11.4</strong> 如双方就本政策相关事项发生争议，适用法律和争议处理方式以《广东二师助手用户协议》及适用法律规定为准。</p>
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
