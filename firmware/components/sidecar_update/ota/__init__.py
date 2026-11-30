# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import esphome.codegen as cg
import esphome.config_validation as cv
from esphome.components.ota import OTAComponent, BASE_OTA_SCHEMA, ota_to_code
from esphome.const import CONF_ID
DEPENDENCIES = ['esp32', 'sidecar_runtime']
ns = cg.esphome_ns.namespace('sidecar_update')
NativeUpdate = ns.class_('NativeUpdate', OTAComponent)
CONFIG_SCHEMA = cv.Schema({cv.GenerateID(): cv.declare_id(NativeUpdate)}).extend(BASE_OTA_SCHEMA).extend(cv.COMPONENT_SCHEMA)
async def to_code(config):
    obj = cg.new_Pvariable(config[CONF_ID])
    await cg.register_component(obj, config)
    await ota_to_code(obj, config)
