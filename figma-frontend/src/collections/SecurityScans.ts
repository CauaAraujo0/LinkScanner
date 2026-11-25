import type { Access, CollectionConfig } from 'payload'

const isAdmin: Access = ({ req }) => req.user?.collection === 'admins'
const isInternalScan: Access = ({ req }) => req.context?.internalScan === true

export const SecurityScans: CollectionConfig = {
  slug: 'security-scans',
  admin: {
    group: 'Segurança',
    useAsTitle: 'hostname',
    defaultColumns: ['hostname', 'verdict', 'riskScore', 'createdAt'],
  },
  access: {
    create: isInternalScan,
    read: isAdmin,
    update: isAdmin,
    delete: isAdmin,
  },
  fields: [
    { name: 'rawUrl', type: 'text', required: true },
    { name: 'normalizedUrl', type: 'text', required: true },
    { name: 'hostname', type: 'text', required: true, index: true },
    {
      name: 'verdict',
      type: 'select',
      required: true,
      options: [
        { label: 'Confiável', value: 'safe' },
        { label: 'Suspeito', value: 'suspicious' },
        { label: 'Fraude', value: 'fraud' },
      ],
    },
    { name: 'riskScore', type: 'number', required: true, min: 0, max: 100 },
    {
      name: 'reasons',
      type: 'array',
      fields: [
        { name: 'code', type: 'text', required: true },
        { name: 'message', type: 'text', required: true },
        {
          name: 'severity',
          type: 'select',
          required: true,
          options: ['low', 'medium', 'high', 'critical'],
        },
      ],
    },
  ],
  timestamps: true,
  versions: false,
}