<script setup>
import { onMounted, computed } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { getDeliveryOrders } from '../../api/delivery'
import { useScrollLoad } from '../../composables/useScrollLoad'
import CommunityFeed from '@/components/community/CommunityFeed.vue'
import AppEmpty from '@/components/ui/AppEmpty.vue'
import { createDeliveryStatusMap } from '../community/communityContent'
import { maskAddress } from '@/utils/mask'

const router = useRouter()
const { t } = useI18n()
const deliveryStatusMap = computed(() => createDeliveryStatusMap(t))

const PAGE_SIZE = 10
const fetchDeliveryData = async (page) => {
  const start = (page - 1) * PAGE_SIZE
  const res = await getDeliveryOrders(start, PAGE_SIZE)
  const rawList = res?.data || []
  const list = Array.isArray(rawList) ? rawList.map((o) => ({
    id: o.orderId,
    status: o.state,
    reward: o.price ?? 0,
    time: o.orderTime,
    size: t('delivery.smallSize'),
    pickup: o.pickupLocation || t('delivery.pickupShort'),
    deliveryAddress: maskAddress(o.deliveryAddress || '')
  })) : []
  return { list, hasMore: list.length >= PAGE_SIZE }
}

const feed = useScrollLoad(fetchDeliveryData)

function getStatusText(status) {
  return deliveryStatusMap.value[status] || t('delivery.unknownStatus')
}

onMounted(() => {
  feed.loadData()
})
</script>

<template>
  <CommunityFeed :feed="feed">
    <template #default="{ items }">
      <ul class="errands">
        <li v-for="item in items" :key="item.id">
          <RouterLink :to="`/delivery/detail/${item.id}`" class="errand">
            <span class="errand__place">{{ item.pickup }}</span>
            <span class="errand__reward display-serif tabular-num">¥{{ Number(item.reward).toFixed(2) }}</span>
            <span class="errand__meta">
              <span>{{ item.size }}</span>
              <span>{{ item.time }}</span>
              <span v-if="item.deliveryAddress">{{ t('delivery.deliveryBadge') }} {{ item.deliveryAddress }}</span>
            </span>
            <span class="errand__status" :class="{ 'errand__status--open': item.status === 0 }">{{ getStatusText(item.status) }}</span>
          </RouterLink>
        </li>
      </ul>
    </template>
    <template #empty>
      <AppEmpty
        category="life"
        :title="t('delivery.empty')"
        :action-text="t('delivery.publish.title')"
        action-variant="primary"
        @action="router.push('/delivery/publish')"
      />
    </template>
  </CommunityFeed>
</template>

<style scoped>
.errands { display: grid; grid-template-columns: repeat(auto-fill, minmax(420px, 1fr)); column-gap: 56px; margin: 0; padding: 0; list-style: none; }

.errand {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: baseline;
  gap: 4px 20px;
  padding: 22px 0;
  border-bottom: 1px solid var(--c-divider);
  color: var(--c-text-1);
  font-weight: 400;
}

.errand__place { font-size: 19px; font-weight: 600; line-height: 1.5; overflow-wrap: anywhere; }
.errand:hover .errand__place { color: var(--c-primary); }
.errand__reward { color: var(--c-kapok); font-size: 27px; line-height: 1.2; }
.errand__meta { display: flex; flex-wrap: wrap; gap: 0 14px; color: var(--c-text-2); font-size: 14px; }
.errand__status { color: var(--c-text-2); font-size: 14px; text-align: right; }
.errand__status--open { color: var(--c-primary-ink); font-weight: 600; }

@media (max-width: 767px) {
  .errands { display: block; padding: 4px 20px 0; }
  .errand { padding: 18px 0; }
}
</style>
