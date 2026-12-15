<script setup lang="ts">
import { computed } from 'vue';
import { renderSafeMarkdown } from '../utils/markdown';

const props = defineProps<{ content: string }>();
const sanitizedHtml = computed(() => renderSafeMarkdown(props.content));
</script>

<template>
  <!-- Sanitised with DOMPurify allow-list in renderSafeMarkdown -->
  <div class="markdown-body" v-html="sanitizedHtml"></div>
</template>
