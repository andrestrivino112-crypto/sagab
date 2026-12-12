import { defineConfig, type Plugin } from 'vite'
import path from 'path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'

/**
 * La hoja global pesa ~15 KiB comprimida. Integrarla en el documento elimina una
 * segunda ida y vuelta bloqueante antes del primer render. El asset también se conserva:
 * los chunks cargados con React.lazy lo incluyen en su mapa de dependencias y deben poder
 * precargarlo después del login.
 */
function inlineEntryCss(): Plugin {
  return {
    name: 'sagab-inline-entry-css',
    apply: 'build',
    enforce: 'post',
    transformIndexHtml: {
      order: 'post',
      handler(html, context) {
        if (!context.bundle) return html
        return html.replace(
          /<link rel="stylesheet" crossorigin href="\/([^\"]+\.css)">/g,
          (tag, fileName: string) => {
            const asset = context.bundle?.[fileName]
            if (!asset || asset.type !== 'asset') return tag
            const css = typeof asset.source === 'string'
              ? asset.source
              : new TextDecoder().decode(asset.source)
            return `<style data-sagab-critical>${css.replace(/<\/style/gi, '<\\/style')}</style>`
          },
        )
      },
    },
  }
}

/** Impide publicar un bundle que mencione un JS/CSS con hash que no fue emitido. */
function validateBundleReferences(): Plugin {
  return {
    name: 'sagab-validate-bundle-references',
    apply: 'build',
    enforce: 'post',
    writeBundle(_options, bundle) {
      const references = new Set<string>()
      const pattern = /["'`]\/?(assets\/[A-Za-z0-9._/-]+\.(?:css|js))["'`]/g

      for (const output of Object.values(bundle)) {
        const source = output.type === 'chunk'
          ? output.code
          : typeof output.source === 'string'
            ? output.source
            : new TextDecoder().decode(output.source)
        for (const match of source.matchAll(pattern)) references.add(match[1])
      }

      const missing = [...references].filter(fileName => !bundle[fileName])
      if (missing.length > 0) {
        throw new Error(`El bundle referencia assets ausentes: ${missing.join(', ')}`)
      }
    },
  }
}

export default defineConfig({
  plugins: [
    // The React and Tailwind plugins are both required for Make, even if
    // Tailwind is not being actively used – do not remove them
    react(),
    tailwindcss(),
    inlineEntryCss(),
    validateBundleReferences(),
  ],
  resolve: {
    alias: {
      // Alias @ to the src directory
      '@': path.resolve(__dirname, './src'),
    },
  },

  // File types to support raw imports. Never add .css, .tsx, or .ts files to this.
  assetsInclude: ['**/*.svg', '**/*.csv'],

  server: {
    host: '127.0.0.1',
    // Mantiene todas las peticiones bajo un solo origen, tanto en localhost como al
    // compartir una demo mediante un subdominio temporal de Cloudflare.
    allowedHosts: ['.trycloudflare.com'],
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },

  // El enlace público debe servir el bundle minificado de `vite build`, no el servidor de
  // desarrollo. Conservamos el mismo proxy de API para que frontend y backend sigan bajo un
  // único origen tanto en la demo pública como al probar el build localmente.
  preview: {
    host: '127.0.0.1',
    allowedHosts: ['.trycloudflare.com'],
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
      },
    },
  },

  build: {
    // Desactivado: un sourcemap en el build de producción expone el código fuente legible
    // del bundle público e infla el tamaño del despliegue (ver INFORME_AUDITORIA.md, hallazgo #11).
    sourcemap: false,
    // Rollup separa automáticamente las vistas cargadas con React.lazy(). No fijamos chunks
    // manuales: hacerlo arrastraba React (y, por dependencia, Recharts/DayPicker) al arranque del
    // login, descargando más de 170 KiB gzip que no se utilizaban en esa pantalla.
  },
})
