import { createCore } from './core.js'
import { mongoStore } from './mongo.js'

export const core = createCore({ store: mongoStore })
