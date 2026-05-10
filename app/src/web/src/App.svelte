<script lang="ts">
  import Home from './routes/Home.svelte'
  import Editor from './routes/Editor.svelte'
  import Capture from './routes/Capture.svelte'
  import Settings from './routes/Settings.svelte'
  import { Native } from './bridge/native'
  import './styles/global.css'

  let page: string = 'home'
  let editorId: string | null = null

  function onHashChange() {
    const hash = window.location.hash.slice(1) || '/home'
    const parts = hash.split('/')
    page = parts[1] || 'home'
    editorId = parts[2] || null
  }

  $: {
    window.addEventListener('hashchange', onHashChange)
    onHashChange()
  }

  // Listen for native navigation events
  Native.on('navigate', (data: any) => {
    window.location.hash = `#/${data.page}${data.id ? '/' + data.id : ''}`
  })
</script>

{#if page === 'home'}
  <Home />
{:else if page === 'editor'}
  <Editor id={editorId} />
{:else if page === 'capture'}
  <Capture />
{:else if page === 'settings'}
  <Settings />
{/if}
