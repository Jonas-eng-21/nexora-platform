/** Meta description da rota pública; rota sem descrição não deixa a da página anterior. */
export function setMetaDescription(description?: string): void {
  let tag = document.head.querySelector<HTMLMetaElement>('meta[name="description"]')
  if (!description) {
    tag?.remove()
    return
  }
  if (!tag) {
    tag = document.createElement('meta')
    tag.name = 'description'
    document.head.append(tag)
  }
  tag.content = description
}
