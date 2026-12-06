import { createRouter, createWebHistory } from 'vue-router'
import i18n from '../i18n'
import { isDemoMockBuild, hasValidDemoMockSession } from '../services/data-source'

const layoutModules = import.meta.glob('../layout/**/*.vue')
const viewModules = import.meta.glob('../views/**/*.vue')

function lazyModule(modules, modulePath) {
  const loader = modules[modulePath]
  if (!loader) {
    throw new Error(`Failed to resolve route component: ${modulePath}`)
  }
  return loader
}

function lazyLayout(relativePath) {
  return lazyModule(layoutModules, `../layout/${relativePath}.vue`)
}

function lazyView(relativePath) {
  return lazyModule(viewModules, `../views/${relativePath}.vue`)
}

const AppLayout = lazyLayout('AppLayout')
const Login = lazyView('Login')
const About = lazyView('About')
const Home = lazyView('Home')
const Schedule = lazyView('schedule/Schedule')
const Profile = lazyView('Profile')
const Grade = lazyView('grade/Grade')
const Cet = lazyView('cet/Cet')
const CetSave = lazyView('cet/CetSave')
const Collection = lazyView('collection/Collection')
const CollectionSearch = lazyView('collection/CollectionSearch')
const CollectionList = lazyView('collection/CollectionList')
const CollectionDetail = lazyView('collection/CollectionDetail')
const Book = lazyView('book/Book')
const CardHub = lazyView('card/CardHub')
const CardSearch = lazyView('card/CardSearch')
const CardList = lazyView('card/CardList')
const CardInfo = lazyView('card/CardInfo')
const Evaluate = lazyView('evaluate/Evaluate')
const Spare = lazyView('spare/Spare')
const KaoyanSearch = lazyView('graduateExam/GraduateExamSearch')
const KaoyanResult = lazyView('graduateExam/GraduateExamResult')
const PeIndex = lazyView('pe/PeIndex')
const NewsList = lazyView('news/NewsList')
const NewsDetail = lazyView('news/NewsDetail')
const Info = lazyView('Info')
const Settings = lazyView('Settings')
const AnnouncementList = lazyView('info/AnnouncementList')
const AnnouncementDetail = lazyView('info/AnnouncementDetail')
const InteractionList = lazyView('info/InteractionList')
const UserPrivacySetting = lazyView('user/PrivacySetting')
const UserFeatureManage = lazyView('user/FeatureManage')
const UserPassword = lazyView('user/Password')
const UserLoginRecord = lazyView('user/LoginRecord')
const UserRealname = lazyView('user/RealName')
const UserBindPhone = lazyView('user/BindPhone')
const UserBindEmail = lazyView('user/BindEmail')
const UserDelete = lazyView('user/DeleteAccount')
const UserDownload = lazyView('user/Download')
const UserFeedback = lazyView('user/Feedback')
const DataIndex = lazyView('data/DataIndex')
const ElectricityFees = lazyView('data/ElectricityFees')
const YellowPage = lazyView('data/YellowPage')
const Security = lazyView('about/Security')
const Account = lazyView('about/Account')
const UserAgreement = lazyView('about/UserAgreement')
const PrivacyPolicy = lazyView('about/PrivacyPolicy')
const CookiePolicy = lazyView('about/CookiePolicy')
const SocialPolicy = lazyView('about/SocialPolicy')
const License = lazyView('about/License')
const IntellectualProperty = lazyView('about/IntellectualProperty')
const SecondHandPolicy = lazyView('about/SecondHandPolicy')
const ErrandPolicy = lazyView('about/ErrandPolicy')
const LostAndFoundPolicy = lazyView('about/LostAndFoundPolicy')
const ThirdPartyServices = lazyView('about/ThirdPartyServices')
const ErshouIndex = lazyView('marketplace/Index')
const ErshouHome = lazyView('marketplace/Home')
const ErshouPublish = lazyView('marketplace/Publish')
const ErshouProfile = lazyView('marketplace/Profile')
const ErshouDetail = lazyView('marketplace/Detail')
const ErshouType = lazyView('marketplace/Type')
const ErshouSearch = lazyView('marketplace/Search')
const LostAndFoundIndex = lazyView('lostandfound/Index')
const LostAndFoundHome = lazyView('lostandfound/Home')
const LostAndFoundPublish = lazyView('lostandfound/Publish')
const LostAndFoundProfile = lazyView('lostandfound/Profile')
const LostAndFoundDetail = lazyView('lostandfound/Detail')
const SecretIndex = lazyView('secret/Index')
const SecretHome = lazyView('secret/Home')
const SecretPublish = lazyView('secret/Publish')
const SecretDetail = lazyView('secret/Detail')
const SecretProfile = lazyView('secret/Profile')
const ExpressIndex = lazyView('express/Index')
const ExpressHome = lazyView('express/Home')
const ExpressPublish = lazyView('express/Publish')
const ExpressSearch = lazyView('express/Search')
const ExpressDetail = lazyView('express/Detail')
const DatingIndex = lazyView('dating/Index')
const DatingHome = lazyView('dating/Home')
const DatingPublish = lazyView('dating/Publish')
const DatingDetail = lazyView('dating/Detail')
const DatingCenter = lazyView('dating/Center')
const TopicIndex = lazyView('topic/Index')
const TopicHome = lazyView('topic/Home')
const TopicPublish = lazyView('topic/Publish')
const TopicSearch = lazyView('topic/Search')
const TopicDetail = lazyView('topic/Detail')
const PhotographIndex = lazyView('photograph/Index')
const PhotographHome = lazyView('photograph/Home')
const PhotographDetail = lazyView('photograph/Detail')
const PhotographPublish = lazyView('photograph/Publish')
const DeliveryIndex = lazyView('delivery/Index')
const DeliveryHome = lazyView('delivery/Home')
const DeliveryPublish = lazyView('delivery/Publish')
const DeliveryDetail = lazyView('delivery/Detail')
const DeliveryMine = lazyView('delivery/Mine')
const SocialUserSearch = lazyView('social/UserSearch')
const SocialUserHome = lazyView('social/UserHome')
const SocialRelationshipList = lazyView('social/RelationshipList')
const SocialBlockList = lazyView('social/BlockList')
const SocialConversationList = lazyView('social/ConversationList')
const SocialChatRoom = lazyView('social/ChatRoom')
const SocialDmPrivacy = lazyView('social/DmPrivacy')

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: Login
  },
  {
    path: '/about',
    name: 'About',
    component: About
  },
  {
    path: '/appearance',
    name: 'Appearance',
    component: () => import('../views/AppearancePage.vue'),
    meta: { titleKey: 'appearance.title', desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/grade',
    name: 'Grade',
    component: Grade,
    meta: { desktopShell: true }
  },
  {
    path: '/schedule',
    name: 'Schedule',
    component: Schedule,
    meta: { desktopShell: true }
  },
  {
    path: '/cet',
    name: 'Cet',
    component: Cet,
    meta: { desktopShell: true }
  },
  {
    path: '/cet/save',
    name: 'CetSave',
    component: CetSave,
    meta: { desktopShell: true }
  },
  // 旧路由兼容重定向：/collection/* → /library/*, /book → /library/borrow
  { path: '/collection', redirect: '/library' },
  { path: '/collection/search', redirect: '/library/search' },
  { path: '/collection/list', redirect: '/library/list' },
  { path: '/collection/detail', redirect: '/library/detail' },
  { path: '/book', redirect: '/library/borrow' },
  {
    path: '/library',
    name: 'Collection',
    component: Collection,
    meta: { desktopShell: true }
  },
  {
    path: '/library/search',
    name: 'CollectionSearch',
    component: CollectionSearch,
    meta: { desktopShell: true }
  },
  {
    path: '/library/list',
    name: 'CollectionList',
    component: CollectionList,
    meta: { desktopShell: true }
  },
  {
    path: '/library/detail',
    name: 'CollectionDetail',
    component: CollectionDetail,
    meta: { desktopShell: true }
  },
  {
    path: '/library/borrow',
    name: 'Book',
    component: Book,
    meta: { desktopShell: true }
  },
  {
    path: '/card',
    name: 'CardHub',
    component: CardHub,
    meta: { desktopShell: true }
  },
  {
    path: '/card/records',
    name: 'CardSearch',
    component: CardSearch,
    meta: { desktopShell: true }
  },
  {
    path: '/card/list',
    name: 'CardList',
    component: CardList,
    meta: { desktopShell: true }
  },
  {
    path: '/card/info',
    name: 'CardInfo',
    component: CardInfo,
    meta: { desktopShell: true }
  },
  {
    path: '/evaluate',
    name: 'Evaluate',
    component: Evaluate,
    meta: { desktopShell: true }
  },
  {
    path: '/spare',
    name: 'Spare',
    component: Spare,
    meta: { desktopShell: true }
  },
  {
    path: '/spare/list',
    redirect: '/spare'
  },
  {
    path: '/kaoyan',
    name: 'KaoyanSearch',
    component: KaoyanSearch,
    meta: { desktopShell: true }
  },
  {
    path: '/kaoyan/result',
    name: 'KaoyanResult',
    component: KaoyanResult,
    meta: { desktopShell: true }
  },
  {
    path: '/pe',
    name: 'PeIndex',
    component: PeIndex,
    meta: { desktopShell: true }
  },
  {
    path: '/news',
    name: 'NewsList',
    component: NewsList,
    meta: { desktopShell: true, sidebarActive: '/info' }
  },
  {
    path: '/news/id/:id',
    name: 'NewsDetail',
    component: NewsDetail,
    meta: { desktopShell: true, sidebarActive: '/info' }
  },
  // 用户相关页面
  {
    path: '/user/privacy-setting',
    name: 'UserPrivacySetting',
    component: UserPrivacySetting,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/feature-manage',
    name: 'UserFeatureManage',
    component: UserFeatureManage,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/password',
    name: 'UserPassword',
    component: UserPassword,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/login-record',
    name: 'UserLoginRecord',
    component: UserLoginRecord,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/realname',
    name: 'UserRealname',
    component: UserRealname,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/bind-phone',
    name: 'UserBindPhone',
    component: UserBindPhone,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/bind-email',
    name: 'UserBindEmail',
    component: UserBindEmail,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/delete',
    name: 'UserDelete',
    component: UserDelete,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/feedback',
    name: 'UserFeedback',
    component: UserFeedback,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/download',
    name: 'UserDownload',
    component: UserDownload,
    meta: { desktopShell: true, sidebarActive: '/settings' }
  },
  {
    path: '/user/avatar-edit',
    name: 'AvatarEdit',
    component: () => import('../views/user/AvatarEdit.vue'),
    meta: { titleKey: 'profile.avatar', desktopShell: true, sidebarActive: '/profile' }
  },
  // 数据查询模块（对应后端 Data 模块）
  {
    path: '/data',
    name: 'DataIndex',
    component: DataIndex,
    meta: { desktopShell: true }
  },
  {
    path: '/data/electricity',
    name: 'ElectricityFees',
    component: ElectricityFees,
    meta: { desktopShell: true }
  },
  {
    path: '/data/yellowpage',
    name: 'YellowPage',
    component: YellowPage,
    meta: { desktopShell: true }
  },
  // About 相关静态页面
  {
    path: '/about/security',
    name: 'Security',
    component: Security
  },
  {
    path: '/about/account',
    name: 'Account',
    component: Account
  },
  {
    path: '/agreement',
    name: 'UserAgreement',
    component: UserAgreement
  },
  {
    path: '/policy/privacy',
    name: 'PrivacyPolicy',
    component: PrivacyPolicy
  },
  {
    path: '/policy/cookie',
    name: 'CookiePolicy',
    component: CookiePolicy
  },
  {
    path: '/policy/social',
    name: 'SocialPolicy',
    component: SocialPolicy
  },
  {
    path: '/policy/secondhand',
    name: 'SecondHandPolicy',
    component: SecondHandPolicy
  },
  {
    path: '/policy/errand',
    name: 'ErrandPolicy',
    component: ErrandPolicy
  },
  {
    path: '/policy/lostandfound',
    name: 'LostAndFoundPolicy',
    component: LostAndFoundPolicy
  },
  {
    path: '/policy/third-party-services',
    name: 'ThirdPartyServices',
    component: ThirdPartyServices
  },
  {
    path: '/license',
    name: 'License',
    component: License
  },
  {
    path: '/policy/intellectualproperty',
    name: 'IntellectualProperty',
    component: IntellectualProperty
  },
  // 二手模块：详情、分类、搜索使用独立路由
  {
    path: '/marketplace/detail/:id',
    name: 'ErshouDetail',
    component: ErshouDetail
  },
  {
    path: '/marketplace/type',
    name: 'ErshouType',
    component: ErshouType
  },
  {
    path: '/marketplace/search',
    name: 'ErshouSearch',
    component: ErshouSearch
  },
  {
    path: '/marketplace',
    component: ErshouIndex,
    redirect: '/marketplace/home',
    children: [
      { path: 'home', name: 'ErshouHome', component: ErshouHome },
      { path: 'publish', name: 'ErshouPublish', component: ErshouPublish },
      { path: 'profile', name: 'ErshouProfile', component: ErshouProfile }
    ]
  },
  // 失物招领模块：详情使用独立路由
  {
    path: '/lostandfound/detail/:id',
    name: 'LostAndFoundDetail',
    component: LostAndFoundDetail
  },
  {
    path: '/lostandfound',
    component: LostAndFoundIndex,
    redirect: '/lostandfound/home',
    children: [
      { path: 'home', name: 'LostAndFoundHome', component: LostAndFoundHome },
      { path: 'publish', name: 'LostAndFoundPublish', component: LostAndFoundPublish },
      { path: 'profile', name: 'LostAndFoundProfile', component: LostAndFoundProfile }
    ]
  },
  // 校园表白墙：详情使用独立路由
  {
    path: '/express/detail/:id',
    name: 'ExpressDetail',
    component: ExpressDetail
  },
  // 校园表白墙主路由，使用黑色 Tabbar 主题
  {
    path: '/express',
    component: ExpressIndex,
    redirect: '/express/home',
    children: [
      { path: 'home', name: 'ExpressHome', component: ExpressHome },
      { path: 'publish', name: 'ExpressPublish', component: ExpressPublish },
      { path: 'search', name: 'ExpressSearch', component: ExpressSearch }
    ]
  },
  // 卖室友/交友模块
  {
    path: '/dating',
    component: DatingIndex,
    redirect: '/dating/home',
    children: [
      { path: 'home', name: 'DatingHome', component: DatingHome },
      { path: 'publish', name: 'DatingPublish', component: DatingPublish },
      { path: 'detail/:id', name: 'DatingDetail', component: DatingDetail },
      { path: 'center', name: 'DatingCenter', component: DatingCenter }
    ]
  },
  // 校园话题主路由，使用绿色 Tabbar 主题
  {
    path: '/topic/detail/:id',
    name: 'TopicDetail',
    component: TopicDetail
  },
  {
    path: '/topic',
    component: TopicIndex,
    redirect: '/topic/home',
    children: [
      { path: 'home', name: 'TopicHome', component: TopicHome },
      { path: 'publish', name: 'TopicPublish', component: TopicPublish },
      { path: 'search', name: 'TopicSearch', component: TopicSearch }
    ]
  },
  // 快递代取主路由
  {
    path: '/delivery',
    component: DeliveryIndex,
    redirect: '/delivery/home',
    children: [
      { path: 'home', name: 'DeliveryHome', component: DeliveryHome },
      { path: 'publish', name: 'DeliveryPublish', component: DeliveryPublish },
      { path: 'mine', name: 'DeliveryMine', component: DeliveryMine }
    ]
  },
  {
    path: '/delivery/detail/:id',
    name: 'DeliveryDetail',
    component: DeliveryDetail
  },
  // 拍好校园模块
  {
    path: '/photograph',
    component: PhotographIndex,
    redirect: '/photograph/home',
    children: [
      { path: 'home', name: 'PhotographHome', component: PhotographHome },
      { path: 'detail/:id', name: 'PhotographDetail', component: PhotographDetail },
      { path: 'publish', name: 'PhotographPublish', component: PhotographPublish }
    ]
  },
  // 校园树洞
  {
    path: '/secret',
    component: SecretIndex,
    redirect: '/secret/home',
    children: [
      { path: 'home', name: 'SecretHome', component: SecretHome },
      { path: 'publish', name: 'SecretPublish', component: SecretPublish },
      { path: 'profile', name: 'SecretProfile', component: SecretProfile },
      { path: 'detail/:id', name: 'SecretDetail', component: SecretDetail }
    ]
  },
  {
    path: '/',
    component: AppLayout,
    redirect: '/home',
    meta: { usesAppLayout: true },
    children: [
      {
        path: 'home',
        name: 'Home',
        component: Home,
        meta: { titleKey: 'tab.home' }
      },
      {
        path: 'info',
        name: 'InfoList',
        component: Info,
        meta: { titleKey: 'tab.info' }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: Profile,
        meta: { titleKey: 'profile.title' }
      },
      {
        path: 'settings',
        name: 'SettingsPage',
        component: Settings,
        meta: { titleKey: 'sidebar.settings' }
      },
      {
        path: 'info/announcements',
        name: 'AnnouncementList',
        component: AnnouncementList,
        meta: { titleKey: 'info.noticeTitle' }
      },
      {
        path: 'info/announcements/:id',
        name: 'AnnouncementDetail',
        component: AnnouncementDetail,
        meta: { titleKey: 'info.noticeTitle' }
      },
      { path: 'info/services', name: 'ServiceMessages', component: InteractionList, meta: { titleKey: 'info.serviceTitle' } },
      {
        path: 'info/interactions',
        name: 'InteractionList',
        component: InteractionList,
        meta: { titleKey: 'info.interactionTitle' }
      },
      {
        path: 'social/search',
        name: 'SocialUserSearch',
        component: SocialUserSearch,
        meta: { titleKey: 'social.searchTitle' }
      },
      {
        path: 'social/users/:id',
        name: 'SocialUserHome',
        component: SocialUserHome,
        meta: { titleKey: 'social.userHomeTitle' }
      },
      {
        path: 'social/users/:id/relationships',
        name: 'SocialRelationshipList',
        component: SocialRelationshipList,
        meta: { titleKey: 'social.relationshipsTitle' }
      },
      {
        path: 'social/blocks',
        name: 'SocialBlockList',
        component: SocialBlockList,
        meta: { titleKey: 'social.blocksTitle' }
      },
      {
        path: 'social/chats',
        name: 'SocialConversationList',
        component: SocialConversationList,
        meta: { titleKey: 'social.chatsTitle' }
      },
      {
        path: 'social/chat/:id',
        name: 'SocialChatRoom',
        component: SocialChatRoom,
        meta: { titleKey: 'social.chatTitle' }
      },
      {
        path: 'social/privacy',
        name: 'SocialDmPrivacy',
        component: SocialDmPrivacy,
        meta: { titleKey: 'social.dmPrivacyTitle' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('../views/NotFound.vue'),
    meta: { title: '404' }
  }
]

export function resolveScrollPosition(_to, _from, savedPosition) {
  if (savedPosition) {
    return savedPosition
  }
  return { left: 0, top: 0 }
}

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: resolveScrollPosition
})

// 与后端 SettingConstantUtils.LOGIN_INTERCEPTOR_EXCEPTION_LIST 同步：无需登录即可访问的路径前缀
export const AUTH_WHITELIST = ['/login', '/logout', '/about', '/agreement', '/policy', '/license', '/announcement', '/download', '/covid19']

export const COMMUNITY_PREFIXES = ['/marketplace', '/lostandfound', '/secret', '/express', '/topic', '/delivery', '/dating', '/photograph']

export function isCommunityPath(path = '') {
  return COMMUNITY_PREFIXES.some(prefix => path === prefix || path.startsWith(prefix + '/'))
}

export function shouldUseDesktopShell(route) {
  if (!route) return false
  const path = route.path || ''
  if (isWhitelisted(path)) return false
  if (isCommunityPath(path)) return true
  if (Array.isArray(route.matched) && route.matched.length > 0) {
    return route.matched.some(record => record.meta?.desktopShell === true)
  }
  return route.meta?.desktopShell === true
}

export function hasDesktopSidebar(route) {
  if (!route) return false
  if (shouldUseDesktopShell(route)) return true
  const path = route.path || ''
  if (isWhitelisted(path)) return false
  if (Array.isArray(route.matched) && route.matched.length > 0) {
    return route.matched.some(record => record.meta?.usesAppLayout === true)
  }
  return route.meta?.usesAppLayout === true
}

export function hasToken(storage = globalThis?.localStorage) {
  const token = storage?.getItem?.('token')
  if (!token) return false
  if (isDemoMockBuild() && !hasValidDemoMockSession(storage)) {
    try {
      storage?.removeItem?.('token')
    } catch (_) {
      // Ignore storage cleanup failures.
    }
    return false
  }
  return true
}

export function isWhitelisted(path) {
  if (path === '/') return true
  return AUTH_WHITELIST.some(prefix => path === prefix || path.startsWith(prefix + '/'))
}

export function resolveNavigationTarget(path, loggedIn) {
  if (path === '/') {
    return loggedIn ? '/home' : '/login'
  }
  if (path === '/login') {
    return loggedIn ? '/home' : null
  }
  if (isWhitelisted(path)) {
    return null
  }
  return loggedIn ? null : '/login'
}

router.beforeEach(to => {
  const redirectTarget = resolveNavigationTarget(to.path, hasToken())
  return redirectTarget ?? true
})

// 固定浏览器标题，禁止根据路由动态修改
router.afterEach(() => {
  if (typeof document !== 'undefined') {
    document.title = i18n.global.t('router.siteTitle')
  }
})

export default router
