export interface VocabularyCategory {
  href: string
  contentHref?: string
  name: string
  version: number
  description?: string
  status: string
  createdBy?: string
  creationDate?: string
  lastUpdateDate?: string
}

export interface VersionMetadata {
  href: string
  contentHref?: string
  latestVersionHref?: string | null
  name: string
  version: number
  description?: string
  changelog?: string
  status: string
  createdBy?: string
  creationDate?: string
  lastUpdateDate?: string
  validationWarnings?: Warning[]
}

export interface Warning {
  code: string
  description: string
  location: string
}

export interface Page<T> {
  page: number
  totalPages: number
  total: number
  pageSize: number
  self: string
  first: string
  prev?: string | null
  next?: string | null
  last?: string | null
  items: T[]
}

export interface ExternalVocabulary {
  href: string
  name: string
  namespaceUri: string
  aliasUris?: string[]
  sourceUri?: string
  description?: string
  createdBy?: string
  creationDate?: string
}
