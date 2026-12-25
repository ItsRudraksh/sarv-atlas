import { describe, expect, it } from 'vitest'
import { canViewOwnCompanyData, getFeatureFlags, DEFAULT_FEATURE_FLAG_CONFIG } from '@/lib/featureTier'
import { DEFAULT_QUERY_STATE } from '@/store/slices/querySlice'
import { validateUploadFile } from '@/features/ingest/UploadDrawer'
import { useAtlasStore } from '@/store'
import type { AuthUser, UploadLimits } from '@/types/atlas'

function makeUser(overrides: Partial<AuthUser>): AuthUser {
  return {
    id: 'u-1',
    email: 'tester@sarvbiolabs.com',
    username: 'tester',
    displayName: 'Test User',
    role: 'VIEWER',
    hierarchyRank: 10,
    permissions: [],
    active: true,
    ...overrides,
  }
}

const TEST_LIMITS: UploadLimits = {
  maxFileSizeBytes: 250 * 1024 * 1024,
  maxFileSizeMb: 250,
  allowedExtensions: ['.xlsx', '.xlsm', '.csv'],
  maxBatchFiles: 10,
  maxTotalWorkbooks: 50,
  currentWorkbooks: 13,
}

function makeFakeFile(name: string, size: number): File {
  return { name, size } as File
}

describe('SarvAtlas v5 Upgrade — Access, Defaults, Upload Limits & Competitors', () => {
  it('grants VIEW_OWN_COMPANY_DATA to SUPER_ADMIN and ADMIN, blocks SUB_ADMIN unless explicitly granted', () => {
    const superAdmin = makeUser({ role: 'SUPER_ADMIN', hierarchyRank: 100, permissions: [] })
    const admin = makeUser({ role: 'ADMIN', hierarchyRank: 50, permissions: [] })
    const subAdminDefault = makeUser({
      role: 'SUB_ADMIN',
      hierarchyRank: 40,
      permissions: ['VIEW_WORKBENCH', 'UPLOAD_WORKBOOK', 'EXPORT_REPORTS'],
    })
    const subAdminGranted = makeUser({
      role: 'SUB_ADMIN',
      hierarchyRank: 40,
      permissions: ['VIEW_WORKBENCH', 'VIEW_OWN_COMPANY_DATA'],
    })
    const viewer = makeUser({ role: 'VIEWER', hierarchyRank: 10, permissions: ['VIEW_WORKBENCH'] })

    expect(canViewOwnCompanyData(superAdmin)).toBe(true)
    expect(canViewOwnCompanyData(admin)).toBe(true)
    expect(canViewOwnCompanyData(subAdminDefault)).toBe(false)
    expect(canViewOwnCompanyData(subAdminGranted)).toBe(true)
    expect(canViewOwnCompanyData(viewer)).toBe(false)

    expect(getFeatureFlags(DEFAULT_FEATURE_FLAG_CONFIG, subAdminDefault).ownCompanyData).toBe(false)
    expect(getFeatureFlags(DEFAULT_FEATURE_FLAG_CONFIG, subAdminGranted).ownCompanyData).toBe(true)
  })

  it('enables auto-clean deduplication by default in DEFAULT_QUERY_STATE', () => {
    expect(DEFAULT_QUERY_STATE.excludeDuplicates).toBe(true)
  })

  it('defaults selectedCompetitors to empty array for dynamic auto-discovery', () => {
    expect(useAtlasStore.getState().selectedCompetitors).toEqual([])
  })

  it('validates upload files against size, extension, empty, batch, and library limits', () => {
    // Valid .xlsx
    expect(validateUploadFile(makeFakeFile('export_jan.xlsx', 1024 * 1024), TEST_LIMITS, 0)).toBeUndefined()
    // Valid .csv
    expect(validateUploadFile(makeFakeFile('export_jan.csv', 5000), TEST_LIMITS, 0)).toBeUndefined()
    // Empty file
    expect(validateUploadFile(makeFakeFile('empty.xlsx', 0), TEST_LIMITS, 0)).toMatch(/empty/i)
    // Oversized file (>250 MB)
    expect(
      validateUploadFile(makeFakeFile('huge.xlsx', 251 * 1024 * 1024), TEST_LIMITS, 0),
    ).toMatch(/250 MB/i)
    // Disallowed extension
    expect(validateUploadFile(makeFakeFile('notes.pdf', 1024), TEST_LIMITS, 0)).toMatch(
      /unsupported file type/i,
    )
    // Batch limit exceeded (index 10 >= 10)
    expect(validateUploadFile(makeFakeFile('file11.xlsx', 1024), TEST_LIMITS, 10)).toMatch(
      /batch limit/i,
    )
    // Library total limit exceeded (currentWorkbooks 49 + index 1 + 1 = 51 > 50)
    expect(
      validateUploadFile(
        makeFakeFile('overflow.xlsx', 1024),
        { ...TEST_LIMITS, currentWorkbooks: 49 },
        1,
      ),
    ).toMatch(/library limit/i)
  })
})
