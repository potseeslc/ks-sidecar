# SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
import esphome.codegen as cg
import esphome.config_validation as cv
from esphome.const import CONF_ID
from esphome.components.esp32 import include_builtin_idf_component, add_idf_sdkconfig_option
from ..sidecar_identity import SidecarIdentity
DEPENDENCIES = ['esp32', 'wifi', 'sidecar_identity']
ns = cg.esphome_ns.namespace('sidecar_server')
SidecarServer = ns.class_('SidecarServer', cg.Component)
CONFIG_SCHEMA = cv.Schema({
    cv.GenerateID(): cv.declare_id(SidecarServer),
    cv.Required('identity'): cv.use_id(SidecarIdentity),
}).extend(cv.COMPONENT_SCHEMA)
async def to_code(config):
    obj = cg.new_Pvariable(config[CONF_ID])
    await cg.register_component(obj, config)
    cg.add(obj.set_identity(await cg.get_variable(config['identity'])))
    include_builtin_idf_component('esp_https_server')
    add_idf_sdkconfig_option('CONFIG_MBEDTLS_TLS_SERVER_AND_CLIENT', True)
    add_idf_sdkconfig_option('CONFIG_MBEDTLS_TLS_CLIENT_ONLY', False)
    add_idf_sdkconfig_option('CONFIG_HTTPD_WS_SUPPORT', True)
    add_idf_sdkconfig_option('CONFIG_HTTPD_WS_PRE_HANDSHAKE_CB_SUPPORT', True)
