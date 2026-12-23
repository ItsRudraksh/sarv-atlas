import { describe, expect, it } from 'vitest'
import {
  getDisplayRank,
  getDisplayRole,
  isAdminRole,
  isSuperAdmin,
} from '@/lib/featureTier'
import { formatInr, formatQtyKgCompact, formatUsd } from '@/lib/format'
import type { AuthUser } from '@/types/atlas'

const RUDRAKSH: AuthUser = {
  id: 'u-1',
  email: 'welcome@sarvbiolabs.com',
  username: 'rudraksh',
  displayName: 'Rudraksh Kapoor',
  role: 'SUPER_ADMIN',
  hierarchyRank: 100,
  active: true,
  permissions: ['VIEW_WORKBENCH', 'UPLOAD_WORKBOOK'],
}

const GAUTAM: AuthUser = {
  id: 'u-2',
  email: 'gautam.gupta@sarvbiolabs.com',
  username: 'gautam',
  displayName: 'Gautam Sir',
  role: 'ADMIN',
  hierarchyRank: 50,
  active: true,
  permissions: ['VIEW_WORKBENCH', 'UPLOAD_WORKBOOK'],
}

const ABHISHEK: AuthUser = {
  id: 'u-3',
  email: 'marketing@sarvbiolabs.com',
  username: 'abhishek',
  displayName: 'Abhishek Sir',
  role: 'SUB_ADMIN',
  hierarchyRank: 20,
  active: true,
  permissions: ['VIEW_WORKBENCH'],
}

describe('Frontend-only SUPER_ADMIN role & rank masking', () => {
  it('displays SUPER_ADMIN as ADMIN with Rank 50, matching manager Gautam Sir', () => {
    expect(getDisplayRole(RUDRAKSH.role)).toBe('ADMIN')
    expect(getDisplayRank(RUDRAKSH.role, RUDRAKSH.hierarchyRank)).toBe(50)

    expect(getDisplayRole(GAUTAM.role)).toBe('ADMIN')
    expect(getDisplayRank(GAUTAM.role, GAUTAM.hierarchyRank)).toBe(50)

    expect(getDisplayRole(ABHISHEK.role)).toBe('SUB_ADMIN')
    expect(getDisplayRank(ABHISHEK.role, ABHISHEK.hierarchyRank)).toBe(20)
  })

  it('preserves internal SUPER_ADMIN privilege checks for Feature Gates', () => {
    expect(isSuperAdmin(RUDRAKSH)).toBe(true)
    expect(isSuperAdmin(GAUTAM)).toBe(false)
    expect(isSuperAdmin(ABHISHEK)).toBe(false)

    expect(isAdminRole(RUDRAKSH)).toBe(true)
    expect(isAdminRole(GAUTAM)).toBe(true)
    expect(isAdminRole(ABHISHEK)).toBe(false)
  })
})

describe('Indian number grouping in compact formatters', () => {
  it('formats large INR Crore totals with en-IN comma grouping', () => {
    expect(formatInr(1_821_620_100_000, true)).toBe('₹1,82,162.01 Cr')
    expect(formatInr(1_306_049_300_000, true)).toBe('₹1,30,604.93 Cr')
    expect(formatInr(85_609_300_000, true)).toBe('₹8,560.93 Cr')
    expect(formatInr(54_285_400_000, true)).toBe('₹5,428.54 Cr')
    expect(formatInr(124_500_000, true)).toBe('₹12.45 Cr')
  })

  it('formats large compact kg and USD values cleanly', () => {
    expect(formatQtyKgCompact(8_643_400_000)).toBe('864.34 Cr kg')
    expect(formatQtyKgCompact(12_345_670_000)).toBe('1,234.57 Cr kg')
    expect(formatUsd(657_890_000_000, true)).toBe('$657.89B')
    expect(formatUsd(1_234_560_000_000, true)).toBe('$1,234.56B')
  })
})
