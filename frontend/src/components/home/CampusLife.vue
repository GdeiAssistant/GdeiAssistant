<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useI18n } from 'vue-i18n'
import request from '@/utils/request'
import { selectCampusLife } from '@/views/homeCampusLife'

const props = defineProps({
  /** Ids of the features the user can open; hidden modules are not requested. */
  featureIds: { type: Array, required: true }
})
defineEmits(['view-all'])

const { t } = useI18n()
const items = ref([])

const SOURCES = {
  ershou: '/marketplace/item/start/0',
  delivery: '/delivery/order/start/0/size/1',
  lostandfound: '/lostandfound/founditem/start/0',
  secret: '/secret/info/start/0/size/1'
}

onMounted(async () => {
  const ids = Object.keys(SOURCES).filter((id) => props.featureIds.includes(id))
  const results = await Promise.allSettled(ids.map((id) => request.get(SOURCES[id], { skipErrorTip: true })))
  const feeds = Object.fromEntries(ids.map((id, index) => [
    id, results[index].status === 'fulfilled' ? results[index].value?.data : null
  ]))
  items.value = selectCampusLife(feeds, t)
})
</script>

<template>
  <section v-if="items.length" class="campus-life" aria-labelledby="campus-life-title">
    <div class="campus-life__head">
      <h2 id="campus-life-title" class="display-serif">{{ t('home.campusLifeTitle') }}</h2>
      <button type="button" class="campus-life__more" @click="$emit('view-all')">{{ t('home.campusLifeMore') }}</button>
    </div>
    <ul class="campus-life__list">
      <li v-for="item in items" :key="item.id">
        <RouterLink :to="item.to" class="campus-life__item">
          <span class="campus-life__module">{{ item.module }}</span>
          <span class="campus-life__title">{{ item.title }}</span>
          <span v-if="item.price || item.meta" class="campus-life__meta">
            <strong v-if="item.price">{{ item.price }}</strong>{{ item.meta }}
          </span>
        </RouterLink>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.campus-life__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
}

.campus-life h2 {
  margin: 0;
  color: var(--c-text-1);
  font-size: 26px;
  line-height: 1.35;
}

.campus-life__more {
  min-height: 44px;
  padding: 0;
  border: 0;
  background: none;
  color: var(--c-primary);
  cursor: pointer;
  font-size: 15px;
}

.campus-life__more:hover { text-decoration: underline; text-underline-offset: 4px; }

.campus-life__list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 0 40px;
  margin: 10px 0 0;
  padding: 0;
  list-style: none;
}

.campus-life__item {
  display: flex;
  height: 100%;
  flex-direction: column;
  gap: 4px;
  padding: 18px 0 20px;
  border-top: 2px solid var(--c-text-1);
  color: var(--c-text-1);
  font-weight: 400;
}

.campus-life__item:hover { border-top-color: var(--c-kapok); color: var(--c-text-1); }

.campus-life__module { color: var(--c-text-2); font-size: 14px; }

.campus-life__title {
  display: -webkit-box;
  overflow: hidden;
  font-size: 17px;
  font-weight: 600;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.campus-life__meta {
  overflow: hidden;
  color: var(--c-text-2);
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.campus-life__meta strong { margin-right: 10px; color: var(--c-kapok); font-weight: 600; }

@media (max-width: 767px) {
  .campus-life__list { grid-template-columns: 1fr; }
  .campus-life__item { padding: 14px 0; border-top: 1px solid var(--c-divider); }
}
</style>
