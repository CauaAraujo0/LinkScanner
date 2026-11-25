import type { Access, CollectionConfig } from 'payload'

const isAdmin: Access = ({ req }) => req.user?.collection === 'admins'
const isInternalScan: Access = ({ req }) => req.context?.internalScan === true

export const ThreatIndicators: CollectionConfig = {
  slug: 'threat-indicators',
  admin: {
    group: 'Segurança',
    useAsTitle: 'value',
    description: 'Base interna de domínios e padrões confirmados como maliciosos.',
  },
  access: {
    create: isAdmin,
    read: ({ req }) => req.user?.collection === 'admins' || req.context?.internalScan === true,
    update: isAdmin,
    delete: isAdmin,
  },
  fields: [
    { name: 'value', type: 'text', required: true, unique: true, index: true },
    {
      name: 'matchType',
      type: 'select',
      required: true,
      defaultValue: 'domain',
      options: [
        { label: 'Domínio exato', value: 'exact' },
        { label: 'Domínio e subdomínios', value: 'domain' },
        { label: 'Contém padrão', value: 'contains' },
      ],
    },
    {
      name: 'category',
      type: 'select',
      required: true,
      options: ['phishing', 'malware', 'fraud', 'spam'],
    },
    { name: 'active', type: 'checkbox', defaultValue: true, required: true },
    { name: 'notes', type: 'textarea' },
  ],
  timestamps: true,
  versions: false,
}