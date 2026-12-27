export interface ProblemIssue {
  type?: string
  detail?: string
  in?: string
  name?: string
  location?: string
}

export interface Problem {
  type?: string
  title?: string
  status?: number
  detail?: string
  instance?: string
  issues?: ProblemIssue[]
  truncated?: boolean
}

export interface PageLinks {
  self?: string | null
  first?: string | null
  prev?: string | null
  next?: string | null
  last?: string | null
}

export interface CollectionPage<T> extends PageLinks {
  page: number
  totalPages: number
  total: number
  pageSize: number
  items: T[]
}

export interface VocabularyCategory {
  href: string
  contentHref: string
  name: string
  version: number
  description: string
  status: 'ACTIVE' | 'DEPRECATED'
  createdBy: string
  creationDate: string
  lastUpdateDate: string
}

export interface VocabularyMetadata {
  href: string
  contentHref: string
  latestVersionHref: string
  name: string
  version: number
  description: string
  changelog: string
  status: 'ACTIVE' | 'DEPRECATED'
  createdBy: string
  creationDate: string
  lastUpdateDate: string
}

export interface VocabularyValidationWarning {
  code: string
  description: string
  location: string
}

export interface VocabularyVersionMetadataResponse extends VocabularyMetadata {
  validationWarnings: VocabularyValidationWarning[]
}

export interface ExternalVocabulary {
  href: string
  name: string
  namespaceUri: string
  aliasUris: string[]
  sourceUri?: string
  description?: string
  createdBy: string
  creationDate: string
}

export interface ListVocabularyParams {
  page: number
  pageSize: number
  sort?: string
  name?: string
  status?: string
  creationDate?: string
}
